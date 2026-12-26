package com.thangkieu.purrlook.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
    /** Back up by itself once a day. */
    val auto: Boolean = true,
    val wifiOnly: Boolean = true,
    /** A backup you asked for on mobile data starts once the phone is on Wi-Fi. */
    val waiting: Boolean = false,
    /** What it's doing now, such as "Backing up…", or null when idle. */
    val busy: String? = null,
    /** Why the last try didn't work, or a short "Restored." */
    val note: String? = null,
    /** A backup this phone can't add to yet, waiting for you to restore or replace it. */
    val found: Sealed? = null,
    /** The backups you can restore, newest first, while you choose one. */
    val choices: List<Sealed> = emptyList(),
    /** A password to ask for before going on. */
    val ask: Ask? = null,
    /** Google's own sign-in screen, waiting to be opened. */
    val signIn: PendingIntent? = null,
)

/** Which password Settings asks for. */
sealed interface Ask {
    /** A new password, to lock backups from now on. */
    data object New : Ask
    /** The password of the backup in Drive. [wrong] after a try that didn't open it. */
    data class Unlock(val backup: Sealed, val wrong: Boolean = false) : Ask
}

/** Google Drive backup: signing in and out, backing up each day, restoring and deleting. What it does is in docs/drive-backup-spec.md. */
object DriveBackup {
    sealed interface Job {
        val doing: String
        data object Save : Job { override val doing = "Backing up…" }
        /** Save over a backup from another phone or an earlier install. */
        data object Replace : Job { override val doing = "Backing up…" }
        /** Look up the backups you can restore. */
        data object Look : Job { override val doing = "Looking for backups…" }
        data class Restore(val backup: Sealed) : Job { override val doing = "Restoring…" }
        data object Delete : Job { override val doing = "Deleting backups…" }
    }

    /** The state of the daily backup. Kept out of Android's own backup, so a new phone gets its own install id. */
    private fun prefs(context: Context) = context.getSharedPreferences("drive_backup", Context.MODE_PRIVATE)
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val now = MutableStateFlow(DriveStatus())
    val status: StateFlow<DriveStatus> = now

    /** What to go on with once you've signed in, or typed a password. */
    private var next: Job? = null

    /** The account you just picked. It's saved with the first backup, so stopping before that leaves you signed out. */
    private var picked: Account? = null

    /** The key made from your password, kept in Purr Widgets' private storage so the daily backup can run. */
    private fun lock(context: Context): Lock? = Lock.restore(prefs(context).getString("lock", null))

    /** Forgetting what was last saved makes the next backup go up even when only the password changed. */
    private fun keep(context: Context, lock: Lock) = prefs(context).edit().putString("lock", lock.saved()).remove("saved").apply()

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
                signedIn = signedIn(context), account = account(context), lastAt = p.getLong("lastAt", 0),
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
        now.update { it.copy(busy = doing, note = null, found = null, choices = emptyList(), ask = null) }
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
        val auth = authorize(app)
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
            is Ask.Unlock -> background(app, "Restoring…") {
                val lock = ask.backup.lockFor(password)
                try {
                    ask.backup.open(lock)
                    // The password is right, so this phone uses it from now on.
                    keep(app, lock)
                    go(app, Job.Restore(ask.backup))
                } catch (e: WrongPassword) {
                    now.update { it.copy(ask = ask.copy(wrong = true)) }
                }
            }
        }
    }

    fun cancelPassword() {
        picked = null
        now.update { it.copy(ask = null) }
    }

    fun dismissFound() {
        picked = null
        now.update { it.copy(found = null) }
    }

    fun dismissChoices() = now.update { it.copy(choices = emptyList()) }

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
        prefs(app).edit().apply {
            listOf("on", "name", "email", "lock", "lastAt", "saved", "waiting", "note").forEach { remove(it) }
        }.apply()
        now.update { it.copy(note = null, found = null, choices = emptyList()) }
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
        if (!on) waitingJob(context)?.let { start(context, it) }
    }

    private fun waitingJob(context: Context): Job? = when (prefs(context).getString("waiting", null)) {
        null -> null
        "replace" -> Job.Replace
        else -> Job.Save
    }

    /** The daily backup. Returns false when it's worth trying again soon. */
    suspend fun daily(context: Context): Boolean {
        val app = context.applicationContext
        if (!signedIn(app) || !auto(app)) return true
        // Three backups are kept, so days without a change mustn't push the older ones out.
        if (digest(app, Store.get(app)) == prefs(app).getString("saved", null)) return true
        return quietly(app, waitingJob(app) ?: Job.Save)
    }

    /** The phone is on Wi-Fi: make the backup you asked for earlier. Returns false when it's worth trying again soon. */
    suspend fun afterWaiting(context: Context): Boolean {
        val app = context.applicationContext
        val job = waitingJob(app)
        return if (!signedIn(app) || job == null) true else quietly(app, job)
    }

    private suspend fun quietly(app: Context, job: Job): Boolean = try {
        val auth = authorize(app)
        if (auth.hasResolution()) throw BackupProblem("Google wants you to sign in again. Tap Back up to Google Drive.")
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
                val steps = BackupSteps(drive, BackupFiles.of(context))
                when (job) {
                    Job.Save -> save(context, steps, replace = false)
                    Job.Replace -> save(context, steps, replace = true)
                    Job.Look -> look(steps)
                    is Job.Restore -> restore(context, steps, job.backup)
                    Job.Delete -> delete(context, steps)
                }
            }
        } catch (e: HttpException) {
            // An old token stays cached on the phone; drop it so the next try gets a new one.
            if (e.code == 401) runCatching {
                Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
            }
            throw e
        }
    }

    private suspend fun save(context: Context, steps: BackupSteps, replace: Boolean) {
        val lock = lock(context)
        val wait = lock != null && wifiOnly(context) && onMobileData(context)
        val state = Store.get(context)
        val at = System.currentTimeMillis()
        val other = withContext(Dispatchers.IO) {
            when {
                // No password yet. If the account already holds a backup, you may want that one instead of a new password.
                lock == null -> if (replace) null else steps.latest()
                wait -> if (replace) null else steps.latest()?.takeIf { it.install != install(context) }
                else -> steps.save(state, install(context), at, lock, replace)
            }
        }
        if (other != null) {
            fail(context, "This Google account already holds a Purr Widgets backup.")
            now.update { it.copy(found = other) }
            return
        }
        if (lock == null) {
            next = if (replace) Job.Replace else Job.Save
            now.update { it.copy(ask = Ask.New) }
            return
        }
        prefs(context).edit().apply {
            putBoolean("on", true)
            picked?.let { putString("name", it.name).putString("email", it.email) }
            if (wait) putString("waiting", if (replace) "replace" else "save")
            else putLong("lastAt", at).putString("saved", digest(context, state)).remove("waiting")
            remove("note")
        }.apply()
        picked = null
        if (wait) BackupWorker.onWifi(context)
        if (auto(context)) BackupWorker.schedule(context, wifiOnly(context))
        now.update { it.copy(note = null) }
        load(context)
    }

    private suspend fun look(steps: BackupSteps) {
        val all = withContext(Dispatchers.IO) { steps.choices() }
        if (all.isEmpty()) throw BackupProblem("There's no Purr Widgets backup in this Google account.")
        now.update { it.copy(choices = all) }
    }

    private suspend fun restore(context: Context, steps: BackupSteps, sealed: Sealed) {
        val lock = lock(context)
        if (lock == null || !sealed.fits(lock)) {
            now.update { it.copy(ask = Ask.Unlock(sealed)) }
            return
        }
        val backup = withContext(Dispatchers.IO) { steps.fetch(sealed, lock) }
        Restore.apply(context, backup)
        // From here on this phone keeps the backup up to date.
        runCatching { save(context, steps, replace = true) }.onFailure { if (it is CancellationException) throw it }
        now.update { it.copy(note = Restore.DONE) }
    }

    /** Auto Backup goes off as well, or tomorrow's run would put back what you just deleted. */
    private suspend fun delete(context: Context, steps: BackupSteps) {
        BackupWorker.stop(context)
        prefs(context).edit().putBoolean("auto", false).remove("waiting").apply()
        load(context)
        withContext(Dispatchers.IO) { steps.clear() }
        prefs(context).edit().remove("lastAt").remove("saved").remove("note").apply()
        load(context)
        now.update { it.copy(note = "All backups deleted. Auto Backup is off.") }
    }

    /** What a backup made now would hold, boiled down to a short code that changes when it does. */
    private fun digest(context: Context, state: AppState): String =
        Lock.b64(MessageDigest.getInstance("SHA-256").digest(BackupJson.write(Backup.of(state, install(context), 0).settled())))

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
    private suspend fun authorize(context: Context): AuthorizationResult {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE)))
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
        e is HttpException && e.code == 403 -> "Google Drive refused (403). The Drive may be full, or the Drive API is off in Google Cloud."
        e is HttpException -> "Google Drive had a problem (${e.code}). Try again later."
        e is IOException -> "No connection to Google Drive. Try again when you're online."
        else -> "Something went wrong. Try again."
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }
}
