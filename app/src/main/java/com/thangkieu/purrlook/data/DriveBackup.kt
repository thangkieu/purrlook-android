package com.thangkieu.purrlook.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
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
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What the Google Drive part of Settings shows. */
data class DriveStatus(
    val on: Boolean = false,
    val lastAt: Long = 0,
    /** What it's doing now, such as "Backing up…", or null when idle. */
    val busy: String? = null,
    /** Why the last try didn't work, or a short "Restored." */
    val note: String? = null,
    /** Another install's backup, waiting for you to restore or replace it. */
    val found: Sealed? = null,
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

/** Google Drive backup: signing in, backing up each day, and restoring. */
object DriveBackup {
    enum class Job { Save, Replace, Restore }

    /** The state of the daily backup. Kept out of Android's own backup, so a new phone gets its own install id. */
    private fun prefs(context: Context) = context.getSharedPreferences("drive_backup", Context.MODE_PRIVATE)
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val now = MutableStateFlow(DriveStatus())
    val status: StateFlow<DriveStatus> = now

    /** What to go on with once you've signed in, or typed a password. */
    private var waiting: Job? = null

    /** The key made from your password, kept in Purr Widgets' private storage so the daily backup can run. */
    private fun lock(context: Context): Lock? = Lock.restore(prefs(context).getString("lock", null))
    private fun keep(context: Context, lock: Lock) = prefs(context).edit().putString("lock", lock.saved()).apply()

    fun load(context: Context) {
        val p = prefs(context)
        now.update { it.copy(on = p.getBoolean("on", false), lastAt = p.getLong("lastAt", 0), note = it.note ?: p.getString("note", null)) }
    }

    internal fun install(context: Context): String {
        val p = prefs(context)
        return p.getString("install", null) ?: UUID.randomUUID().toString().also { p.edit().putString("install", it).apply() }
    }

    /** Runs in the background, so closing Settings doesn't stop it. */
    fun start(context: Context, job: Job) {
        val app = context.applicationContext
        background(app, if (job == Job.Restore) "Restoring…" else "Backing up…") { go(app, job) }
    }

    private fun background(app: Context, doing: String, work: suspend () -> Unit) {
        if (now.value.busy != null) return
        now.update { it.copy(busy = doing, note = null, found = null, ask = null) }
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
            waiting = job
            now.update { it.copy(signIn = pending) }
        } else {
            work(app, job, auth.accessToken)
        }
    }

    fun changePassword() {
        waiting = Job.Save
        now.update { it.copy(ask = Ask.New, note = null) }
    }

    /** You typed the password asked for: go on with the backup or restore. */
    fun password(context: Context, ask: Ask, password: String) {
        val app = context.applicationContext
        when (ask) {
            Ask.New -> {
                val job = waiting ?: Job.Save
                background(app, "Backing up…") {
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
                    go(app, Job.Restore)
                } catch (e: WrongPassword) {
                    now.update { it.copy(ask = ask.copy(wrong = true)) }
                }
            }
        }
    }

    fun cancelPassword() = now.update { it.copy(ask = null) }

    /** Google's sign-in screen has been opened, so it isn't opened twice. */
    fun signInShown() = now.update { it.copy(signIn = null) }

    /** Back from Google's sign-in screen: go on with what you asked for. */
    fun signedIn(context: Context, data: Intent?) {
        val app = context.applicationContext
        val job = waiting ?: return
        waiting = null
        try {
            Identity.getAuthorizationClient(app).getAuthorizationResultFromIntent(data)
            start(app, job)
        } catch (e: ApiException) {
            fail(app, words(e))
        }
    }

    fun turnOff(context: Context) {
        prefs(context).edit().putBoolean("on", false).remove("note").apply()
        BackupWorker.stop(context)
        now.update { it.copy(on = false, note = null, found = null) }
    }

    fun dismissFound() = now.update { it.copy(found = null) }

    /** The daily backup. Returns false when it's worth trying again soon. */
    suspend fun daily(context: Context): Boolean {
        val app = context.applicationContext
        if (!prefs(app).getBoolean("on", false)) return true
        return try {
            val auth = authorize(app)
            if (auth.hasResolution()) throw BackupProblem("Google wants you to sign in again. Tap Back up now.")
            work(app, Job.Save, auth.accessToken)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(app, words(e))
            e is BackupProblem || e !is IOException
        }
    }

    private suspend fun work(context: Context, job: Job, token: String?) {
        if (token == null) throw BackupProblem("Google didn't let Purr Widgets in. Try again.")
        try {
            Restore.one {
                val steps = BackupSteps(Drive(token), Photos.dir(context))
                if (job == Job.Restore) restore(context, steps) else save(context, steps, job == Job.Replace)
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
        val at = System.currentTimeMillis()
        val lock = lock(context)
        val other = withContext(Dispatchers.IO) {
            if (lock != null) steps.save(Store.get(context), install(context), at, lock, replace)
            // No password yet. If the account already holds a backup, you may want that one instead of a new password.
            else if (replace) null else steps.latest()?.takeIf { it.install != install(context) }
        }
        if (other != null) {
            fail(context, "This Google account holds a backup from another phone or an earlier install.")
            now.update { it.copy(found = other) }
            return
        }
        if (lock == null) {
            waiting = if (replace) Job.Replace else Job.Save
            now.update { it.copy(ask = Ask.New) }
            return
        }
        prefs(context).edit().putBoolean("on", true).putLong("lastAt", at).remove("note").apply()
        BackupWorker.schedule(context)
        now.update { it.copy(on = true, lastAt = at, note = null) }
    }

    private suspend fun restore(context: Context, steps: BackupSteps) {
        val sealed = withContext(Dispatchers.IO) { steps.latest() }
            ?: throw BackupProblem("There's no Purr Widgets backup in this Google account.")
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

    private fun fail(context: Context, why: String) {
        prefs(context).edit().putString("note", why).apply()
        now.update { it.copy(note = why) }
    }

    private suspend fun authorize(context: Context): AuthorizationResult =
        Identity.getAuthorizationClient(context)
            .authorize(AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build())
            .await()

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
