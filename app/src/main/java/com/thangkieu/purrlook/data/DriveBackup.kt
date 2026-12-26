package com.thangkieu.purrlook.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Backup
import com.thangkieu.purrlook.work.BackupWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What the Google Drive part of Settings shows. */
data class DriveStatus(
    val signedIn: Boolean = false,
    /** Whose Drive it is, or null until Google has said. */
    val account: Account? = null,
    val lastAt: Long = 0,
    /** How many backups from this phone are in Drive. */
    val count: Int = 0,
    /** Back up by itself once a week. */
    val auto: Boolean = true,
    val wifiOnly: Boolean = true,
    /** A backup you asked for on mobile data starts once the phone is on Wi-Fi. */
    val waiting: Boolean = false,
    /** What it's doing now, such as "Backing up…", or null when idle. */
    val busy: String? = null,
    /** Why the last try didn't work, or a short "Restored." */
    val note: String? = null,
    /** A backup already in the account you've just signed in to, waiting for you to restore it or start afresh. */
    val found: Choice? = null,
    /** The backups you can restore, newest first, while you choose one. Empty when there are none, null when not choosing. */
    val choices: List<Choice>? = null,
    /** The choices come from the hidden folder of versions up to 1.3. */
    val oldChoices: Boolean = false,
    /** An unlocked backup, while Settings shows what's in it and asks whether to restore it. */
    val ready: Ready? = null,
    /** A password to ask for before going on. */
    val ask: Ask? = null,
    /** Google's own sign-in screen, waiting to be opened. */
    val signIn: PendingIntent? = null,
)

/** What to show before a restore: which backup, and when it was made and what's in it as the backup itself says. */
data class Ready(val choice: Choice, val madeAt: Long, val contents: String)

/** Which password Settings asks for. */
sealed interface Ask {
    /** A new password, to lock backups from now on. */
    data object New : Ask
    /** The password of the backup in Drive. [wrong] after a try that didn't open it. */
    data class Unlock(val backup: Choice, val wrong: Boolean = false) : Ask
}

/** Google Drive backup: signing in and out, backing up each week, restoring and deleting. What it does is in docs/drive-backup-spec.md. */
object DriveBackup {
    sealed interface Job {
        val doing: String
        data object Save : Job { override val doing = "Backing up…" }
        /** Set a new password and save, though the account already holds backups. Those stay. */
        data object Fresh : Job { override val doing = "Backing up…" }
        /** Look up the backups you can restore, or with [old] the ones versions up to 1.3 made. */
        data class Look(val old: Boolean = false) : Job { override val doing = "Looking for backups…" }
        /** Download a backup and see what's in it. */
        data class Open(val backup: Choice) : Job { override val doing = "Opening the backup…" }
        /** Restore the backup that's [DriveStatus.ready]. */
        data class Restore(val backup: Choice) : Job { override val doing = "Restoring…" }
        data object Delete : Job { override val doing = "Deleting backups…" }
    }

    /** The state of the weekly backup. Kept out of Android's own backup, so a new phone gets its own install id. */
    private fun prefs(context: Context) = context.getSharedPreferences("drive_backup", Context.MODE_PRIVATE)
    /** Only the files Purr Widgets makes. */
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    /** The hidden folder of versions up to 1.3. Asked for only when you look for backups from then. */
    private const val OLD_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private const val WEEK = 7 * 24 * 60 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val now = MutableStateFlow(DriveStatus())
    val status: StateFlow<DriveStatus> = now

    /** What to go on with once you've signed in, or typed a password. */
    private var next: Job? = null

    /** The account you just picked. It's saved with the first backup, so stopping before that leaves you signed out. */
    private var picked: Account? = null

    /** The backup you're looking at, with the key that opens it once it's known. */
    private class Opened(val choice: Choice, val sealed: Sealed, val lock: Lock?)
    private var opened: Opened? = null

    /** The key made from your password, kept in Purr Widgets' private storage so the weekly backup can run. */
    private fun lock(context: Context): Lock? = Lock.restore(prefs(context).getString("lock", null))

    /** Forgetting what was last saved makes the next backup go up even when only the password changed. */
    private fun keep(context: Context, lock: Lock) = prefs(context).edit().putString("lock", lock.saved()).remove("sent").apply()

    private fun signedIn(context: Context) = prefs(context).getBoolean("on", false)
    private fun wifiOnly(context: Context) = prefs(context).getBoolean("wifiOnly", true)
    private fun auto(context: Context) = prefs(context).getBoolean("auto", true)

    private fun account(context: Context): Account? {
        val p = prefs(context)
        return p.getString("email", null)?.let { Account(p.getString("name", null).orEmpty(), it) }
    }

    /** Shows what's saved on the phone. */
    fun load(context: Context) {
        val p = prefs(context)
        now.update {
            it.copy(
                signedIn = signedIn(context), account = account(context), lastAt = p.getLong("lastAt", 0), count = p.getInt("count", 0),
                auto = auto(context), wifiOnly = wifiOnly(context), waiting = p.contains("waiting"), note = p.getString("note", null) ?: it.note,
            )
        }
    }

    internal fun install(context: Context): String {
        val p = prefs(context)
        return p.getString("install", null) ?: UUID.randomUUID().toString().also { p.edit().putString("install", it).apply() }
    }

    /** Runs in the background, so closing Settings doesn't stop it. */
    fun start(context: Context, job: Job) {
        val app = context.applicationContext
        background(app, job.doing) { go(app, job) }
    }

    private fun background(app: Context, doing: String, work: suspend () -> Unit) {
        if (now.value.busy != null) return
        prefs(app).edit().remove("note").apply()
        now.update { it.copy(busy = doing, note = null, found = null, choices = null, ready = null, ask = null) }
        scope.launch {
            try {
                work()
            } catch (e: Exception) {
                fail(app, words(e))
            } finally {
                now.update { it.copy(busy = null) }
            }
        }
    }

    private suspend fun go(app: Context, job: Job) {
        val auth = authorize(app, job)
        val pending = auth.pendingIntent
        if (auth.hasResolution() && pending != null) {
            next = job
            now.update { it.copy(signIn = pending) }
        } else {
            work(app, job, auth.accessToken)
        }
    }

    fun changePassword() {
        next = Job.Save
        now.update { it.copy(ask = Ask.New, note = null) }
    }

    /** You typed the password asked for: go on with the backup or restore. */
    fun password(context: Context, ask: Ask, password: String) {
        val app = context.applicationContext
        when (ask) {
            Ask.New -> {
                val job = next ?: Job.Save
                background(app, job.doing) {
                    keep(app, Lock.new(password))
                    go(app, job)
                }
            }
            is Ask.Unlock -> background(app, "Opening the backup…") {
                val it = opened?.takeIf { o -> o.choice == ask.backup } ?: return@background go(app, Job.Open(ask.backup))
                val lock = it.sealed.lockFor(password)
                try {
                    show(Opened(it.choice, it.sealed, lock))
                } catch (e: WrongPassword) {
                    now.update { it.copy(ask = ask.copy(wrong = true)) }
                }
            }
        }
    }

    fun cancelPassword() {
        picked = null
        opened = null
        now.update { it.copy(ask = null) }
    }

    fun dismissFound() {
        picked = null
        now.update { it.copy(found = null) }
    }

    fun dismissChoices() = now.update { it.copy(choices = null) }

    fun dismissReady() {
        picked = null
        opened = null
        now.update { it.copy(ready = null) }
    }

    /** Google's sign-in screen has been opened, so it isn't opened twice. */
    fun signInShown() = now.update { it.copy(signIn = null) }

    /** Back from Google's sign-in screen: go on with what you asked for, in the account you picked. */
    fun signedIn(context: Context, data: Intent?) {
        val app = context.applicationContext
        val job = next ?: return
        next = null
        try {
            val auth = Identity.getAuthorizationClient(app).getAuthorizationResultFromIntent(data)
            background(app, job.doing) { work(app, job, auth.accessToken) }
        } catch (e: ApiException) {
            fail(app, words(e))
        }
    }

    /**
     * Leaves the Google account. Its backups stay in Drive. The password's key goes too, so another
     * account never gets a backup locked with a password nobody was asked for.
     */
    fun signOut(context: Context) {
        val app = context.applicationContext
        BackupWorker.stop(app)
        picked = null
        opened = null
        prefs(app).edit().apply {
            listOf("on", "name", "email", "lock", "lastAt", "count", "sent", "waiting", "note").forEach { remove(it) }
        }.apply()
        now.update { it.copy(note = null, found = null, choices = null, ready = null) }
        load(app)
        // Makes Google ask which account to use next time. If it fails, SELECT_ACCOUNT below still asks.
        scope.launch { runCatching { Identity.getSignInClient(app).signOut().await() } }
    }

    fun setAuto(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("auto", on).apply()
        if (on) BackupWorker.schedule(context, wifiOnly(context)) else BackupWorker.stopDaily(context)
        load(context)
    }

    fun setWifiOnly(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("wifiOnly", on).apply()
        if (auto(context)) BackupWorker.schedule(context, on)
        load(context)
        // The backup that waited for Wi-Fi needn't any more.
        if (!on && prefs(context).contains("waiting")) start(context, Job.Save)
    }

    /** Looks whether the weekly backup is due and makes it. Returns false when it's worth trying again soon. */
    suspend fun weekly(context: Context): Boolean {
        val app = context.applicationContext
        val p = prefs(app)
        if (!signedIn(app) || !auto(app)) return true
        val state = Store.get(app)
        // A phone with nothing on it, such as a new one, mustn't push out the backups you may need.
        if (backup(app, state).isEmpty) return true
        // Only a week after the last one, and only if something changed, so five backups reach back at least five weeks.
        // The day's look isn't always at the same hour, hence the two hours. "sent" is missing after a new password.
        val sent = p.getString("sent", null)
        val since = System.currentTimeMillis() - p.getLong("lastAt", 0)
        if (sent != null && !p.contains("waiting") && (since in 0 until WEEK - 2 * 60 * 60 * 1000L || digest(app, state) == sent)) return true
        return quietly(app, Job.Save)
    }

    /** The phone is on Wi-Fi: make the backup you asked for earlier. Returns false when it's worth trying again soon. */
    suspend fun afterWaiting(context: Context): Boolean {
        val app = context.applicationContext
        return if (!signedIn(app) || !prefs(app).contains("waiting")) true else quietly(app, Job.Save)
    }

    private suspend fun quietly(app: Context, job: Job): Boolean = try {
        val auth = authorize(app, job)
        if (auth.hasResolution()) throw BackupProblem("Google needs your permission again before Auto Backup can go on. Tap Back up to Google Drive.")
        work(app, job, auth.accessToken)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        fail(app, words(e))
        e is BackupProblem || e !is IOException
    }

    private suspend fun work(context: Context, job: Job, token: String?) {
        if (token == null) throw BackupProblem("Google didn't let Purr Widgets in. Try again.")
        try {
            Restore.one {
                val drive = Drive(token)
                // Only for showing whose Drive it is, so a backup goes on without it.
                if (picked == null && account(context) == null) {
                    picked = runCatching { drive.account() }.onFailure { if (it is CancellationException) throw it }.getOrNull()
                }
                val steps = steps(context, drive)
                // Read with the same token, which covers the old folder only when one of its backups is asked for.
                fun from(old: Boolean) = if (old) steps(context, Drive(token, hidden = true), old = true) else steps
                when (job) {
                    Job.Save -> save(context, steps)
                    Job.Fresh -> save(context, steps, fresh = true)
                    is Job.Look -> look(from(job.old), job.old)
                    is Job.Open -> open(context, from(job.backup.old), job.backup)
                    is Job.Restore -> restore(context, from(job.backup.old), steps, job.backup)
                    Job.Delete -> delete(context, steps)
                }
            }
        } catch (e: HttpException) {
            // An old token, or one without the permission, stays cached on the phone; drop it so the next try gets a new one.
            if (e.code == 401 || e.reason in NO_PERMISSION) runCatching {
                Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
            }
            throw e
        }
    }

    private fun steps(context: Context, drive: Drive, old: Boolean = false) =
        BackupSteps(drive, BackupFiles.of(context), install(context), deviceName(context), old)

    /** The name you gave the phone in Android's settings, or its model. */
    private fun deviceName(context: Context): String =
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.trim()?.ifEmpty { null } ?: Build.MODEL

    /** [asked] is false when it comes along with something else, which never backs up an app with nothing in it. */
    private suspend fun save(context: Context, steps: BackupSteps, fresh: Boolean = false, asked: Boolean = signedIn(context)) {
        val lock = lock(context)
        if (lock == null) {
            // No password yet. If the account already holds a backup, you may want that one instead of a new password.
            val other = if (fresh) null else withContext(Dispatchers.IO) { steps.choices().firstOrNull() }
            if (other != null) {
                now.update { it.copy(found = other) }
            } else {
                next = Job.Save
                now.update { it.copy(ask = Ask.New) }
            }
            return
        }
        val state = Store.get(context)
        val at = System.currentTimeMillis()
        val skip = !asked && backup(context, state).isEmpty
        val wait = !skip && wifiOnly(context) && onMobileData(context)
        val count = if (skip || wait) 0 else withContext(Dispatchers.IO) { steps.save(state, at, lock) }
        prefs(context).edit().apply {
            putBoolean("on", true)
            picked?.let { putString("name", it.name).putString("email", it.email) }
            if (wait) putString("waiting", "save")
            else if (!skip) putLong("lastAt", at).putInt("count", count).putString("sent", digest(context, state)).remove("waiting")
            remove("note")
        }.apply()
        picked = null
        if (wait) BackupWorker.onWifi(context)
        if (auto(context)) BackupWorker.schedule(context, wifiOnly(context))
        now.update { it.copy(note = if (skip) "Signed in. There's nothing on this phone to back up yet." else null) }
        load(context)
    }

    private suspend fun look(steps: BackupSteps, old: Boolean) {
        val all = withContext(Dispatchers.IO) { steps.choices() }
        now.update { it.copy(choices = all, oldChoices = old) }
    }

    private suspend fun open(context: Context, steps: BackupSteps, choice: Choice) {
        val sealed = withContext(Dispatchers.IO) { steps.read(choice) }
        val mine = lock(context)?.takeIf { sealed.fits(it) }
        val it = Opened(choice, sealed, mine)
        opened = it
        if (mine == null) now.update { it.copy(ask = Ask.Unlock(choice)) } else show(it)
    }

    /** Shows what's in the backup and asks before anything changes. */
    private suspend fun show(it: Opened) {
        val backup = withContext(Dispatchers.Default) { it.sealed.open(it.lock!!) }
        opened = it
        now.update { s -> s.copy(ready = Ready(it.choice, backup.madeAt, backup.contents())) }
    }

    /** [from] has the backup; [steps] is where this phone saves its own. */
    private suspend fun restore(context: Context, from: BackupSteps, steps: BackupSteps, choice: Choice) {
        val it = opened?.takeIf { it.choice == choice && it.lock != null } ?: return open(context, from, choice)
        val lock = it.lock!!
        val backup = withContext(Dispatchers.IO) { from.fetch(it.sealed, lock) }
        Restore.apply(context, backup)
        opened = null
        // A phone without a password of its own goes on with this one.
        if (lock(context) == null) keep(context, lock)
        prefs(context).edit().apply {
            putBoolean("on", true)
            picked?.let { putString("name", it.name).putString("email", it.email) }
        }.apply()
        if (auto(context)) BackupWorker.schedule(context, wifiOnly(context))
        load(context)
        val done = Restore.done(context, backup)
        // From here on this phone keeps its own backup up to date.
        val saved = runCatching { save(context, steps, asked = false) }.onFailure { if (it is CancellationException) throw it }.isSuccess
        now.update { it.copy(note = if (saved) done else "$done It couldn't be backed up from this phone yet, so tap Back up to Google Drive later.") }
    }

    /** Auto Backup goes off as well, or tomorrow's run would put back what you just deleted. */
    private suspend fun delete(context: Context, steps: BackupSteps) {
        BackupWorker.stop(context)
        prefs(context).edit().putBoolean("auto", false).remove("waiting").apply()
        load(context)
        withContext(Dispatchers.IO) { steps.clear() }
        prefs(context).edit().remove("lastAt").remove("count").remove("sent").remove("note").apply()
        load(context)
        now.update { it.copy(note = "All backups deleted. Auto Backup is off.") }
    }

    /** What a backup made now would hold. */
    private fun backup(context: Context, state: AppState): Backup = BackupFiles.of(context).backup(state, install(context), 0)

    /** That, boiled down to a short code that changes when it does. */
    private fun digest(context: Context, state: AppState): String =
        Lock.b64(MessageDigest.getInstance("SHA-256").digest(BackupJson.write(backup(context, state).settled())))

    /** True on mobile data, and on Wi-Fi that Android is told to treat like it, such as another phone's hotspot. */
    private fun onMobileData(context: Context): Boolean {
        val net = context.getSystemService(ConnectivityManager::class.java)
        val now = net.getNetworkCapabilities(net.activeNetwork) ?: return false
        return !now.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun fail(context: Context, why: String) {
        prefs(context).edit().putString("note", why).apply()
        now.update { it.copy(note = why) }
    }

    /** Asks which account to use when signed out, and otherwise stays with the one you picked. */
    private suspend fun authorize(context: Context, job: Job): AuthorizationResult {
        val old = when (job) {
            is Job.Look -> job.old
            is Job.Open -> job.backup.old
            is Job.Restore -> job.backup.old
            else -> false
        }
        val request = AuthorizationRequest.builder().setRequestedScopes(listOfNotNull(Scope(SCOPE), Scope(OLD_SCOPE).takeIf { old }))
        val mine = picked ?: account(context)
        if (mine != null && mine.email.isNotEmpty()) request.setAccount(android.accounts.Account(mine.email, "com.google"))
        else if (mine == null && !signedIn(context)) request.setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
        return Identity.getAuthorizationClient(context).authorize(request.build()).await()
    }

    private fun words(e: Exception): String = when {
        e is BackupProblem -> e.message.orEmpty()
        e is WrongPassword -> "The backup can't be opened. It may be damaged."
        e is ApiException && e.statusCode == CommonStatusCodes.DEVELOPER_ERROR ->
            "Google doesn't know this build of Purr Widgets yet. Its signing key has to be added in Google Cloud."
        e is ApiException && e.statusCode == CommonStatusCodes.CANCELED -> "Sign-in was cancelled."
        e is ApiException && e.statusCode == CommonStatusCodes.NETWORK_ERROR -> "No connection. Try again when you're online."
        e is ApiException -> "Google sign-in didn't work (code ${e.statusCode})."
        e is HttpException && e.code == 401 -> "Google asked Purr Widgets to sign in again. Try once more."
        e is HttpException && e.reason == "storageQuotaExceeded" -> "Your Google Drive is full, so nothing was backed up. Free up some space there and try again."
        e is HttpException && e.reason in NO_PERMISSION -> "Purr Widgets doesn't have permission to use your Google Drive. Try again and tick the box that allows it."
        e is HttpException && e.reason == "accessNotConfigured" -> "The Google Drive API is off for this app in Google Cloud."
        e is HttpException && (e.code == 429 || e.reason.contains("ateLimitExceeded")) -> "Google Drive is busy. Try again in a few minutes."
        e is HttpException && e.code == 404 -> "That file is no longer in Google Drive. Look for backups again."
        e is HttpException && e.code == 403 -> "Google Drive refused (403${if (e.reason.isEmpty()) "" else ", ${e.reason}"}). Sign out, then sign in again."
        e is HttpException -> "Google Drive had a problem (${e.code}). Try again later."
        e is IOException -> "No connection to Google Drive. Try again when you're online."
        else -> "Something went wrong. Try again."
    }

    private val NO_PERMISSION = setOf("insufficientPermissions", "insufficientScopes", "ACCESS_TOKEN_SCOPE_INSUFFICIENT")

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }
}
