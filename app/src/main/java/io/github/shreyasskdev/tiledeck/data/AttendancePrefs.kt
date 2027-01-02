package io.github.shreyasskdev.tiledeck.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.security.KeyStore

/**
 * Stores the Etlab username/password and the last fetched attendance result
 * in EncryptedSharedPreferences, so credentials never sit in plain text on
 * the device. Also stores optional per-subject name overrides -- Etlab's
 * API already gives us real subject names, but you can shorten/rename them
 * here if you want (e.g. "Analog & Digital Communication" -> "ADC").
 *
 * NOTE: EncryptedSharedPreferences.create() must not be called more than
 * once per file per process -- doing so can return a stale snapshot and it
 * is also expensive. We therefore build the SharedPreferences lazily and
 * cache it in a companion object, so both the Activity and the Glance widget
 * share the same in-memory instance.
 */
class AttendancePrefs(context: Context) {

    private val prefs: SharedPreferences = getOrCreate(context.applicationContext)

    // ── Credentials ──────────────────────────────────────────────────────────

    fun saveAccount(account: Account) {
        val editor = prefs.edit()
        // Another account's pages must never show up after switching users.
        if (!account.isSameStudentAs(getAccount())) {
            prefs.all.keys.filter { it.startsWith(CACHE_PREFIX) }.forEach { editor.remove(it) }
            editor.remove(KEY_LAST_RESULT).remove(KEY_LAST_TIMETABLE).remove(KEY_LAST_UPDATED)
        }
        editor
            .putString(KEY_COLLEGE, account.college.id)
            .putString(KEY_USERNAME, account.username)
            .putString(KEY_PASSWORD, account.password)
            .commit()   // synchronous: widget reads this immediately after
    }

    /** Signs [account] in and keeps what was fetched for it, as one step. */
    fun saveSignIn(account: Account, fetched: EtlabRepository.FetchResult) =
        synchronized(accountLock) {
            saveAccount(account)
            saveFetched(fetched)
        }

    /** Keeps a background refresh, unless another account signed in while it was running. */
    fun saveRefresh(account: Account, fetched: EtlabRepository.FetchResult): Boolean =
        synchronized(accountLock) {
            if (!account.isSameStudentAs(getAccount())) return false
            saveFetched(fetched)
            true
        }

    private fun saveFetched(fetched: EtlabRepository.FetchResult) {
        saveLastResult(fetched.attendance)
        fetched.timetable?.let { saveLastTimetable(it) }
        // The backup server doesn't name the semester. The last known one is then still the best guess.
        fetched.semesterId?.takeIf { it.isNotBlank() }?.let { saveCache(CURRENT_SEMESTER, it) }
        prefs.edit().remove(KEY_REJECTED_LOGINS).commit()
        savedFetches.update { it + 1 }
    }

    // ── Rejected background logins ───────────────────────────────────────────

    /** How often in a row Etlab turned down the saved login in the background. */
    fun getRejectedLogins(): Int = prefs.getInt(KEY_REJECTED_LOGINS, 0)

    /** Counts a turned-down login, unless another account signed in while it was running. */
    fun addRejectedLogin(account: Account) = synchronized(accountLock) {
        val current = getAccount() ?: return@synchronized
        if (!account.isSameStudentAs(current) || account.password != current.password) return@synchronized
        prefs.edit().putInt(KEY_REJECTED_LOGINS, getRejectedLogins() + 1).commit()
        savedFetches.update { it + 1 }
    }

    /**
     * True once background updates have given up. The password was probably changed, and more wrong
     * tries could lock the student out of Etlab, so they have to sign in again first.
     */
    fun updatesStopped(): Boolean = getRejectedLogins() >= MAX_REJECTED_LOGINS

    fun getAccount(): Account? {
        val username = prefs.getString(KEY_USERNAME, null) ?: return null
        val password = prefs.getString(KEY_PASSWORD, null) ?: return null
        // Versions up to 2.6.0 only knew LBSCEK and didn't save a college.
        val college = findCollege(prefs.getString(KEY_COLLEGE, LBSCEK.id)) ?: return null
        return Account(college, username, password)
    }

    fun hasCredentials(): Boolean = getAccount() != null

    // ── Last fetched result ──────────────────────────────────────────────────

    fun saveLastResult(result: AttendanceResult) {
        prefs.edit()
            .putString(KEY_LAST_RESULT, result.toJson())
            .putLong(KEY_LAST_UPDATED, System.currentTimeMillis())
            .commit()   // synchronous
    }

    fun saveLastTimetable(result: TimetableResult) {
        prefs.edit()
            .putString(KEY_LAST_TIMETABLE, result.toJson())
            .commit()   // synchronous
    }

    fun getLastResult(): AttendanceResult? =
        prefs.getString(KEY_LAST_RESULT, null)?.let {
            runCatching { AttendanceResult.fromJson(it) }.getOrNull()
        }

    fun getLastTimetable(): TimetableResult? =
        prefs.getString(KEY_LAST_TIMETABLE, null)?.let {
            runCatching { TimetableResult.fromJson(it) }.getOrNull()
        }

    /** When attendance was last fetched, or 0 if it never was. */
    fun getLastUpdated(): Long = prefs.getLong(KEY_LAST_UPDATED, 0L)

    fun getLastUpdatedText(): String {
        val ts = prefs.getLong(KEY_LAST_UPDATED, 0L)
        if (ts == 0L) return "Not set up yet"
        val minutesAgo = (System.currentTimeMillis() - ts) / 60000
        return when {
            minutesAgo < 1 -> "Updated just now"
            minutesAgo < 60 -> "Updated ${minutesAgo}m ago"
            minutesAgo < 60 * 24 -> "Updated ${minutesAgo / 60}h ago"
            else -> "Updated ${minutesAgo / (60 * 24)}d ago"
        }
    }

    // ── Subject name overrides ───────────────────────────────────────────────

    /** Optional per-subject display-name override, keyed by course code. */
    fun saveSubjectNames(names: Map<String, String>) {
        val json = JSONObject()
        names.forEach { (code, name) -> json.put(code, name) }
        prefs.edit()
            .putString(KEY_SUBJECT_NAMES, json.toString())
            .commit()   // synchronous
    }

    fun getSubjectNames(): Map<String, String> {
        val raw = prefs.getString(KEY_SUBJECT_NAMES, null) ?: return emptyMap()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        return json.keys().asSequence().associateWith { json.getString(it) }
    }

    fun saveUseCustomNames(useCustom: Boolean) {
        prefs.edit()
            .putBoolean(KEY_USE_CUSTOM_NAMES, useCustom)
            .commit()   // synchronous
    }

    fun getUseCustomNames(): Boolean =
        prefs.getBoolean(KEY_USE_CUSTOM_NAMES, true)

    // ── Background refresh frequency ──────────────────────────────────────────

    fun saveRefreshIntervalMinutes(minutes: Long) {
        prefs.edit()
            .putLong(KEY_REFRESH_INTERVAL, minutes)
            .commit()   // synchronous
    }

    fun getRefreshIntervalMinutes(): Long =
        prefs.getLong(KEY_REFRESH_INTERVAL, 60L) // Default 60 mins (1 hour)

    // ── Tweaks ────────────────────────────────────────────────────────────────

    fun saveCutoffs(cutoffs: Cutoffs) {
        prefs.edit()
            .putInt(KEY_CUTOFF_SAFE, cutoffs.safe)
            .putInt(KEY_CUTOFF_EXCELLENT, cutoffs.excellent)
            .commit()   // synchronous
    }

    fun getCutoffs(): Cutoffs = Cutoffs(
        safe = prefs.getInt(KEY_CUTOFF_SAFE, 75),
        excellent = prefs.getInt(KEY_CUTOFF_EXCELLENT, 85),
    )

    fun saveIncludeDutyLeave(include: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_DUTY_LEAVE, include).commit()   // synchronous
    }

    /** On until the student turns it off. */
    fun getIncludeDutyLeave(): Boolean = prefs.getBoolean(KEY_INCLUDE_DUTY_LEAVE, true)

    /** The last result the way the user wants to see it. Use this for anything on screen. */
    fun getLastResultForDisplay(): AttendanceResult? = getLastResult()?.view(getIncludeDutyLeave())

    fun saveNoticePrefs(notices: NoticePrefs) {
        prefs.edit()
            .putBoolean(KEY_NOTIFY_ABSENCES, notices.absences)
            .putBoolean(KEY_NOTIFY_LOW, notices.lowAttendance)
            .putBoolean(KEY_NOTIFY_ASSIGNMENTS, notices.assignments)
            .commit()   // synchronous
    }

    fun getNoticePrefs(): NoticePrefs = NoticePrefs(
        absences = prefs.getBoolean(KEY_NOTIFY_ABSENCES, false),
        lowAttendance = prefs.getBoolean(KEY_NOTIFY_LOW, false),
        assignments = prefs.getBoolean(KEY_NOTIFY_ASSIGNMENTS, false),
    )

    fun saveThemeMode(name: String) {
        prefs.edit().putString(KEY_THEME_MODE, name).commit()   // synchronous
    }

    fun getThemeMode(): String? = prefs.getString(KEY_THEME_MODE, null)

    fun saveWallpaperColors(use: Boolean) {
        prefs.edit().putBoolean(KEY_WALLPAPER_COLORS, use).commit()   // synchronous
    }

    /** On unless it was turned off. */
    fun getWallpaperColors(): Boolean = prefs.getBoolean(KEY_WALLPAPER_COLORS, true)

    fun saveDisplayName(name: String) {
        prefs.edit().putString(KEY_DISPLAY_NAME, name).commit()   // synchronous
    }

    fun getDisplayName(): String = prefs.getString(KEY_DISPLAY_NAME, null).orEmpty()

    // ── Cached pages (calendar months, assignments, results) ──────────────────

    fun saveCache(key: String, json: String) {
        prefs.edit().putString(CACHE_PREFIX + key, json).commit()   // synchronous
    }

    fun getCache(key: String): String? = prefs.getString(CACHE_PREFIX + key, null)

    fun getCoursework(): Coursework? =
        getCache(Coursework.CACHE_KEY)?.let { runCatching { Coursework.fromJson(it) }.getOrNull() }

    fun getCurrentSemesterId(): String? = getCache(CURRENT_SEMESTER)

    companion object {
        private const val CURRENT_SEMESTER = "current_semester"
        private const val MAX_REJECTED_LOGINS = 3

        private val savedFetches = MutableStateFlow(0)

        /** Changes whenever new attendance is saved or a login is turned down, so an open screen can show it. */
        val fetches: StateFlow<Int> get() = savedFetches

        private val accountLock = Any()

        private const val TAG = "AttendancePrefs"
        private const val PREFS_FILE = "etlab_attendance_prefs"

        private const val KEY_COLLEGE = "college"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD = "password"
        private const val KEY_LAST_RESULT = "last_result"
        private const val KEY_LAST_TIMETABLE = "last_timetable"
        private const val KEY_LAST_UPDATED = "last_updated"
        private const val KEY_SUBJECT_NAMES = "subject_names"
        private const val KEY_USE_CUSTOM_NAMES = "use_custom_names"
        private const val KEY_REFRESH_INTERVAL = "refresh_interval_minutes"
        private const val KEY_CUTOFF_SAFE = "cutoff_safe"
        private const val KEY_CUTOFF_EXCELLENT = "cutoff_excellent"
        private const val KEY_INCLUDE_DUTY_LEAVE = "include_duty_leave"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_WALLPAPER_COLORS = "wallpaper_colors"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_REJECTED_LOGINS = "rejected_logins"
        private const val KEY_NOTIFY_ABSENCES = "notify_absences"
        private const val KEY_NOTIFY_LOW = "notify_low_attendance"
        private const val KEY_NOTIFY_ASSIGNMENTS = "notify_assignments"
        private const val CACHE_PREFIX = "cache_"

        // Volatile because it may be touched from Activity + Worker + Glance
        // threads. Double-checked locking keeps us to one instance per process.
        @Volatile
        private var instance: SharedPreferences? = null

        private fun getOrCreate(appContext: Context): SharedPreferences {
            instance?.let { return it }
            synchronized(this) {
                instance?.let { return it }

                val opened = runCatching { open(appContext) }
                    // Android's key store sometimes fails for a moment, so ask twice.
                    .recoverCatching {
                        Log.w(TAG, "Couldn't open the saved data, trying again", it)
                        Thread.sleep(200)
                        open(appContext)
                    }
                    // The key no longer fits the file, for example after moving to another phone.
                    // Nothing in it can be read again, so start fresh instead of crashing every time.
                    .getOrElse {
                        Log.e(TAG, "Saved data can't be read, starting fresh", it)
                        appContext.deleteSharedPreferences(PREFS_FILE)
                        runCatching {
                            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                                .deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
                        }
                        open(appContext)
                    }
                instance = opened
                return opened
            }
        }

        private fun open(appContext: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                appContext,
                PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }
}