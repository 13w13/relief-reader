// SPDX-FileCopyrightText: 2026 Re.L contributors
// SPDX-License-Identifier: GPL-3.0-or-later
package io.relais.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.relais.api.CountryFilter
import io.relais.api.RelaisJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    produceMigrations = { listOf(ReadingStepMigration, UpdateDismissedMigration()) },
)

data class Settings(
    val onboardingDone: Boolean = false,
    /**
     * The tour (issue 37) waits to be shown: set when the first launch setup ends, cleared by Skip
     * or Start reading. Absent from a 0.6.x file, so a reader who updates never gets it uninvited.
     */
    val tourPending: Boolean = false,
    /** Appname entered on the phone. Never displayed again, never logged. */
    val userAppname: String? = null,
    val digestEnabled: Boolean = false,
    val digestHour: Int = 8,
    val digestMinute: Int = 0,
    /** -1 means forever. */
    val historyDays: Int = 365,
    val lastSyncAt: Long = 0,
    val lastHeadlinesRefreshAt: Long = 0,
    val lastDigestAt: Long = 0,
    val lastCleanupAt: Long = 0,
    val countriesFetchedAt: Long = 0,
    val blockedUntil: Long = 0,
    val accessDenied: Boolean = false,
    val recentSearches: List<String> = emptyList(),
    val rssBannerSeen: Boolean = false,
    /** The banner of a PDF's text view shows on its first opening only (v0.4). */
    val pdfTextBannerSeen: Boolean = false,
    /** Article text size, an index into TextStep (Theme.kt); stored by name ([READING_STEPS]). */
    val readingSize: Int = DEFAULT_READING_SIZE,
    /** "Load images": ALWAYS, WIFI or NEVER (LoadImages), for the pile and the reports (lot 3, C). */
    val loadImages: String = "ALWAYS",
    /** "Display" (theme-compose.md 12.6): the name of a DisplaySize, Compact when unset. */
    val display: String? = null,
    /** Last opening of Following: its feed marks what was posted since (12.3). */
    val followingVisitAt: Long = 0,
    /** Today (P14): the last time it was on screen, and what counts as new during this visit. */
    val todaySeenAt: Long = 0,
    val todaySince: Long = 0,
    /** "Connect to ReliefWeb" was answered: in onboarding, or once after an update (v0.3.1). */
    val connectAsked: Boolean = false,
    /** The versionCode whose "What's new" was shown, or noted at a first install (13.4). */
    val whatsNewSeen: Int = 0,
    /** Times the "Select a passage" banner showed: twice at most (12.7). */
    val selectionTips: Int = 0,
    /** Pinned documents sent back to their list with "Hide" (produit/passe-v0.2.md, 3.1). */
    val hiddenPins: Set<Long> = emptySet(),
    /** "Alerts for new appeals and flash updates" (passe-v0.2.md, 6): off by default. */
    val alerts: Boolean = false,
    /** Alerts sent today (UTC day), for the caps: one per followed item, three in all. */
    val alertDay: String = "",
    val alertScopes: Set<String> = emptySet(),
    val alertCount: Int = 0,
    /** "Download PDFs on Wi-Fi": the PDFs of the newest key documents of what you follow (PreloadWorker). */
    val preloadPdfs: Boolean = true,
    /** The space for the PDFs of reports not saved, in MB (issue 6): one of PdfCache.CAPS_MB. */
    val pdfCapMb: Int = PdfCache.DEFAULT_CAP_MB,
    /** "Check for new versions" (Settings > About): on by default; off, no request (UpdateCheck). */
    val updateCheck: Boolean = true,
    /** The last request to GitHub for the latest release, answered or not. */
    val updateCheckedAt: Long = 0,
    /** The latest release found: its version ("0.5.2"), its page, and its APK (none from 0.6.x). */
    val updateVersion: String? = null,
    val updateUrl: String? = null,
    val updateApk: String? = null,
    /** The version below which that release asks to update (its notes); none from 0.6.x. */
    val updateMinimum: String? = null,
    /** "This version of Re.L is 2 months old" closed with "Not now": hidden for 14 days (Aging). */
    val agedDismissedAt: Long = 0,
    /**
     * The version whose notice was closed with "Not now", and when: it shows again 3 days later
     * (UpdateCheck.NOT_NOW_FOR), and a newer version at once (16/11).
     */
    val updateDismissed: String? = null,
    val updateDismissedAt: Long = 0,
    /** GitHub refused for its quota: no automatic check before this time (UpdateCheck). */
    val updateHeldUntil: Long = 0,
    /** "Appearance": the name of an [Appearance], System when unset (v0.6). */
    val appearance: String = Appearance.SYSTEM.name,
    /** "Colour palette": the name of a [ColorPalette], Default when unset (v0.9). */
    val palette: String = ColorPalette.DEFAULT.name,
    /** "High contrast" (Settings > Accessibility): WCAG AAA palette and non-color text cues. */
    val highContrast: Boolean = false,
    /** "Sans-serif reading text" (Settings > Accessibility): Inter instead of Literata in reports/PDFs. */
    val sansReading: Boolean = false,
)

/** The first launch setup shows until it is done: never again for a reader who updates. */
val Settings.needsOnboarding: Boolean get() = !onboardingDone

/** The tour comes after the first launch setup, once, and never uninvited after an update. */
val Settings.showsTour: Boolean get() = onboardingDone && tourPending

/**
 * After the onboarding, "Connect to ReliefWeb" shows once more only for a phone with no appname
 * at all (none entered, none built in) that never answered it: an update from an APK with the
 * built-in appname to the public one (v0.3.1).
 */
fun needsConnect(s: Settings, builtInAppname: String): Boolean =
    s.onboardingDone && !s.connectAsked && s.userAppname.isNullOrBlank() && builtInAppname.isBlank()

/** What MainActivity shows, in this order: the first launch, the tour, Connect, then the app. */
enum class AppScreen { LOADING, ONBOARDING, TOUR, CONNECT, MAIN }

/**
 * Only [AppScreen.MAIN] takes notifications' reports and ReliefWeb links (17/11): a link shared
 * during the first launch waits for the setup, the tour and Connect to end.
 */
fun appScreen(s: Settings?, builtInAppname: String): AppScreen = when {
    s == null -> AppScreen.LOADING
    s.needsOnboarding -> AppScreen.ONBOARDING
    s.showsTour -> AppScreen.TOUR
    needsConnect(s, builtInAppname) -> AppScreen.CONNECT
    else -> AppScreen.MAIN
}

/**
 * The report text steps by name, smallest first: the order of TextStep (Theme.kt), checked by a
 * test. The step is stored by its name since v0.6, so that a step added at either end moves no
 * one's choice.
 */
val READING_STEPS = listOf("Smallest", "Smaller", "Small", "Default", "Large", "Larger")

/** Small: the report text step of the Compact display (12.6). Its index in [READING_STEPS]. */
const val DEFAULT_READING_SIZE = 2

/** The index of a stored step name; Small when unset or unknown. */
fun readingIndex(name: String?): Int = READING_STEPS.indexOf(name).takeIf { it >= 0 } ?: DEFAULT_READING_SIZE

/** The stored name of a step index. */
fun readingName(index: Int): String = READING_STEPS[index.coerceIn(READING_STEPS.indices)]

/**
 * Up to v0.5 the step was stored as an index into five steps, Smaller (15 sp) first. v0.6 adds
 * Smallest (14 sp) before them, which would move every stored index by one. This migration runs
 * once, before the first read: it turns the old index into the step's name and removes it, so a
 * reader on Small or Large keeps exactly the same size.
 */
object ReadingStepMigration : androidx.datastore.core.DataMigration<Preferences> {
    val OLD_STEPS = listOf("Smaller", "Small", "Default", "Large", "Larger")
    val OLD_KEY = intPreferencesKey("reading_size")
    val KEY = stringPreferencesKey("reading_step")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = currentData[OLD_KEY] != null

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        val old = prefs[OLD_KEY]
        if (prefs[KEY] == null) prefs[KEY] = OLD_STEPS.getOrNull(old ?: -1) ?: OLD_STEPS[1]
        prefs.remove(OLD_KEY)
        return prefs.toPreferences()
    }

    override suspend fun cleanUp() {}
}

/**
 * "Not now" stored by 0.6.x has a version and no date: it is dated at the update (16/11), so its
 * notice comes back 3 days later instead of never, and nothing reads a missing date.
 */
class UpdateDismissedMigration(private val now: () -> Long = System::currentTimeMillis) : androidx.datastore.core.DataMigration<Preferences> {
    companion object {
        val VERSION = stringPreferencesKey("update_dismissed")
        val AT = longPreferencesKey("update_dismissed_at")
    }

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = currentData[VERSION] != null && currentData[AT] == null

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        prefs[AT] = now()
        return prefs.toPreferences()
    }

    override suspend fun cleanUp() {}
}

/** What a country page remembers (produit/filtres-following.md 3.1): its tab and its filters. */
@Serializable
data class CountryPrefs(val tab: String? = null, val filter: CountryFilter = CountryFilter())

/**
 * The settings in DataStore. [store] is the app's one file, "settings"; a test passes its own, so
 * that it never shares the process's single store with another test.
 */
class SettingsStore(
    context: Context,
    private val store: DataStore<Preferences> = context.dataStore,
) {
    private object Keys {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val tourPending = booleanPreferencesKey("tour_pending")
        val userAppname = stringPreferencesKey("user_appname")
        val digestEnabled = booleanPreferencesKey("digest_enabled")
        val digestHour = intPreferencesKey("digest_hour")
        val digestMinute = intPreferencesKey("digest_minute")
        val historyDays = intPreferencesKey("history_days")
        val lastSyncAt = longPreferencesKey("last_sync_at")
        val lastHeadlinesRefreshAt = longPreferencesKey("last_headlines_refresh_at")
        val lastDigestAt = longPreferencesKey("last_digest_at")
        val lastCleanupAt = longPreferencesKey("last_cleanup_at")
        val countriesFetchedAt = longPreferencesKey("countries_fetched_at")
        val blockedUntil = longPreferencesKey("blocked_until")
        val accessDenied = booleanPreferencesKey("access_denied")
        val recentSearches = stringPreferencesKey("recent_searches")
        val rssBannerSeen = booleanPreferencesKey("rss_banner_seen")
        val pdfTextBannerSeen = booleanPreferencesKey("pdf_text_banner_seen")
        val readingStep = ReadingStepMigration.KEY
        val loadImages = stringPreferencesKey("load_images")
        val display = stringPreferencesKey("display_size")
        val followingVisitAt = longPreferencesKey("following_visit_at")
        val todaySeenAt = longPreferencesKey("today_seen_at")
        val whatsNewSeen = intPreferencesKey("whats_new_seen")
        val connectAsked = booleanPreferencesKey("connect_asked")
        val todaySince = longPreferencesKey("today_since")
        val selectionTips = intPreferencesKey("selection_tips")
        val hiddenPins = stringSetPreferencesKey("hidden_pins")
        val alerts = booleanPreferencesKey("alerts")
        val alertDay = stringPreferencesKey("alert_day")
        val alertScopes = stringSetPreferencesKey("alert_scopes")
        val alertCount = intPreferencesKey("alert_count")
        val preloadPdfs = booleanPreferencesKey("preload_pdfs")
        val pdfCapMb = intPreferencesKey("pdf_cap_mb")
        val updateCheck = booleanPreferencesKey("update_check")
        val updateCheckedAt = longPreferencesKey("update_checked_at")
        val updateVersion = stringPreferencesKey("update_version")
        val updateUrl = stringPreferencesKey("update_url")
        val updateApk = stringPreferencesKey("update_apk")
        val updateMinimum = stringPreferencesKey("update_minimum")
        val agedDismissedAt = longPreferencesKey("aged_dismissed_at")
        val updateDismissed = stringPreferencesKey("update_dismissed")
        val updateDismissedAt = UpdateDismissedMigration.AT
        val updateHeldUntil = longPreferencesKey("update_held_until")
        val appearance = stringPreferencesKey("appearance")
        val palette = stringPreferencesKey("palette")
        val highContrast = booleanPreferencesKey("high_contrast")
        val sansReading = booleanPreferencesKey("sans_reading")
        fun country(id: Long) = stringPreferencesKey("country_$id")
    }

    val flow: Flow<Settings> = store.data.map { p ->
        Settings(
            onboardingDone = p[Keys.onboardingDone] ?: false,
            tourPending = p[Keys.tourPending] ?: false,
            userAppname = p[Keys.userAppname]?.takeIf { it.isNotBlank() },
            digestEnabled = p[Keys.digestEnabled] ?: false,
            digestHour = p[Keys.digestHour] ?: 8,
            digestMinute = p[Keys.digestMinute] ?: 0,
            historyDays = p[Keys.historyDays] ?: 365,
            lastSyncAt = p[Keys.lastSyncAt] ?: 0,
            lastHeadlinesRefreshAt = p[Keys.lastHeadlinesRefreshAt] ?: 0,
            lastDigestAt = p[Keys.lastDigestAt] ?: 0,
            lastCleanupAt = p[Keys.lastCleanupAt] ?: 0,
            countriesFetchedAt = p[Keys.countriesFetchedAt] ?: 0,
            blockedUntil = p[Keys.blockedUntil] ?: 0,
            accessDenied = p[Keys.accessDenied] ?: false,
            recentSearches = p[Keys.recentSearches]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
            rssBannerSeen = p[Keys.rssBannerSeen] ?: false,
            pdfTextBannerSeen = p[Keys.pdfTextBannerSeen] ?: false,
            readingSize = readingIndex(p[Keys.readingStep]),
            loadImages = p[Keys.loadImages] ?: "ALWAYS",
            display = p[Keys.display],
            followingVisitAt = p[Keys.followingVisitAt] ?: 0,
            todaySeenAt = p[Keys.todaySeenAt] ?: 0,
            whatsNewSeen = p[Keys.whatsNewSeen] ?: 0,
            connectAsked = p[Keys.connectAsked] ?: false,
            todaySince = p[Keys.todaySince] ?: 0,
            selectionTips = p[Keys.selectionTips] ?: 0,
            hiddenPins = p[Keys.hiddenPins].orEmpty().mapNotNull { it.toLongOrNull() }.toSet(),
            alerts = p[Keys.alerts] ?: false,
            alertDay = p[Keys.alertDay].orEmpty(),
            alertScopes = p[Keys.alertScopes].orEmpty(),
            alertCount = p[Keys.alertCount] ?: 0,
            preloadPdfs = p[Keys.preloadPdfs] ?: true,
            pdfCapMb = p[Keys.pdfCapMb] ?: PdfCache.DEFAULT_CAP_MB,
            updateCheck = p[Keys.updateCheck] ?: true,
            updateCheckedAt = p[Keys.updateCheckedAt] ?: 0,
            updateVersion = p[Keys.updateVersion],
            updateUrl = p[Keys.updateUrl],
            updateApk = p[Keys.updateApk],
            updateMinimum = p[Keys.updateMinimum],
            agedDismissedAt = p[Keys.agedDismissedAt] ?: 0,
            updateDismissed = p[Keys.updateDismissed],
            updateDismissedAt = p[Keys.updateDismissedAt] ?: 0,
            updateHeldUntil = p[Keys.updateHeldUntil] ?: 0,
            appearance = Appearance.of(p[Keys.appearance]).name,
            palette = ColorPalette.of(p[Keys.palette]).name,
            highContrast = p[Keys.highContrast] ?: false,
            sansReading = p[Keys.sansReading] ?: false,
        )
    }

    fun countryPrefs(id: Long): Flow<CountryPrefs> = store.data.map { p ->
        p[Keys.country(id)]?.let { runCatching { RelaisJson.decodeFromString(CountryPrefs.serializer(), it) }.getOrNull() } ?: CountryPrefs()
    }

    suspend fun setCountryPrefs(id: Long, prefs: CountryPrefs) = store.edit {
        if (prefs == CountryPrefs()) it.remove(Keys.country(id))
        else it[Keys.country(id)] = RelaisJson.encodeToString(CountryPrefs.serializer(), prefs)
    }

    suspend fun current(): Settings = flow.first()

    /** The end of the first launch setup: the tour comes next, once (issue 37). */
    suspend fun setOnboardingDone() = store.edit {
        it[Keys.onboardingDone] = true
        it[Keys.connectAsked] = true
        it[Keys.tourPending] = true
    }

    /** "Skip" or "Start reading": the tour is seen, and only Settings opens it again. */
    suspend fun setTourSeen() = store.edit { it[Keys.tourPending] = false }

    suspend fun setConnectAsked() = store.edit { it[Keys.connectAsked] = true }

    suspend fun setUserAppname(value: String?) = store.edit {
        if (value.isNullOrBlank()) it.remove(Keys.userAppname) else it[Keys.userAppname] = value.trim()
        it[Keys.accessDenied] = false
        it[Keys.blockedUntil] = 0
    }

    suspend fun setDigest(enabled: Boolean, hour: Int? = null, minute: Int? = null) = store.edit {
        it[Keys.digestEnabled] = enabled
        if (hour != null) it[Keys.digestHour] = hour
        if (minute != null) it[Keys.digestMinute] = minute
    }

    suspend fun setHistoryDays(days: Int) = store.edit { it[Keys.historyDays] = days }
    suspend fun setLastSyncAt(at: Long) = store.edit { it[Keys.lastSyncAt] = at }
    suspend fun setLastHeadlinesRefreshAt(at: Long) = store.edit { it[Keys.lastHeadlinesRefreshAt] = at }
    suspend fun setLastDigestAt(at: Long) = store.edit { it[Keys.lastDigestAt] = at }
    suspend fun setLastCleanupAt(at: Long) = store.edit { it[Keys.lastCleanupAt] = at }
    suspend fun setCountriesFetchedAt(at: Long) = store.edit { it[Keys.countriesFetchedAt] = at }
    suspend fun setBlockedUntil(at: Long) = store.edit { it[Keys.blockedUntil] = at }
    suspend fun setAccessDenied(denied: Boolean) = store.edit { it[Keys.accessDenied] = denied }
    suspend fun setRssBannerSeen() = store.edit { it[Keys.rssBannerSeen] = true }
    suspend fun setPdfTextBannerSeen() = store.edit { it[Keys.pdfTextBannerSeen] = true }
    suspend fun setLoadImages(mode: String) = store.edit { it[Keys.loadImages] = mode }
    suspend fun setReadingSize(index: Int) = store.edit { it[Keys.readingStep] = readingName(index) }

    /** A display level brings the report text to its starting step (12.6). */
    suspend fun setDisplay(name: String, readingSize: Int) = store.edit {
        it[Keys.display] = name
        it[Keys.readingStep] = readingName(readingSize)
    }

    suspend fun setAppearance(appearance: Appearance) = store.edit { it[Keys.appearance] = appearance.name }

    suspend fun setPalette(palette: ColorPalette) = store.edit { it[Keys.palette] = palette.name }

    suspend fun setHighContrast(on: Boolean) = store.edit { it[Keys.highContrast] = on }

    suspend fun setSansReading(on: Boolean) = store.edit { it[Keys.sansReading] = on }

    suspend fun setFollowingVisitAt(at: Long) = store.edit { it[Keys.followingVisitAt] = at }

    /**
     * Today comes on screen (P14): after more than 30 minutes away, a new visit starts, and what
     * was posted since the end of the last one is new. Within a visit, new stays new.
     */
    suspend fun startTodayVisit(now: Long, gap: Long) = store.edit {
        val seen = it[Keys.todaySeenAt] ?: 0L
        if (now - seen > gap) it[Keys.todaySince] = if (seen > 0) seen else now - 24 * 3_600_000L
        it[Keys.todaySeenAt] = now
    }

    suspend fun setTodaySeenAt(at: Long) = store.edit { it[Keys.todaySeenAt] = at }

    suspend fun setWhatsNewSeen(versionCode: Int) = store.edit { it[Keys.whatsNewSeen] = versionCode }
    suspend fun countSelectionTip() = store.edit { it[Keys.selectionTips] = (it[Keys.selectionTips] ?: 0) + 1 }
    suspend fun setAlerts(on: Boolean) = store.edit { it[Keys.alerts] = on }
    suspend fun setPreloadPdfs(on: Boolean) = store.edit { it[Keys.preloadPdfs] = on }
    suspend fun setPdfCapMb(mb: Int) = store.edit { it[Keys.pdfCapMb] = mb }
    suspend fun setUpdateCheck(on: Boolean) = store.edit { it[Keys.updateCheck] = on }

    /**
     * A check of the latest release: its time always; the release only when one was read. Its APK
     * goes with it: a release without a valid one removes the address of the previous release.
     */
    suspend fun recordUpdateCheck(at: Long, found: LatestRelease?) = store.edit {
        it[Keys.updateCheckedAt] = at
        if (found != null) {
            it[Keys.updateVersion] = found.version
            it[Keys.updateUrl] = found.url
            val apk = found.apk
            if (apk != null) it[Keys.updateApk] = apk else it.remove(Keys.updateApk)
            // The minimum goes with its release too: a release without one asks nothing.
            val minimum = found.minimum
            if (minimum != null) it[Keys.updateMinimum] = minimum else it.remove(Keys.updateMinimum)
        }
    }

    /** "Not now": this version, and when, so that its notice comes back 3 days later. */
    suspend fun dismissUpdate(version: String, at: Long = System.currentTimeMillis()) = store.edit {
        it[Keys.updateDismissed] = version
        it[Keys.updateDismissedAt] = at
    }

    suspend fun holdUpdateCheck(until: Long) = store.edit { it[Keys.updateHeldUntil] = until }

    /** "Not now" on the reminder that this version is old: back in 14 days. */
    suspend fun dismissAged(at: Long = System.currentTimeMillis()) = store.edit { it[Keys.agedDismissedAt] = at }

    /** A Check now found a newer version: "Not now" no longer hides it (review of PR 44). */
    suspend fun clearUpdateDismissed() = store.edit {
        it.remove(Keys.updateDismissed)
        it.remove(Keys.updateDismissedAt)
    }

    /** Keeps the 50 latest hidden pins: older ones have long left the 30-day window. */
    suspend fun hidePin(reportId: Long) = store.edit { p ->
        p[Keys.hiddenPins] = (p[Keys.hiddenPins].orEmpty() + reportId.toString()).toList().takeLast(50).toSet()
    }

    /** Records the alerts sent today; a new day starts the count again. */
    suspend fun recordAlerts(day: String, scopes: Set<String>, count: Int) = store.edit { p ->
        val sameDay = p[Keys.alertDay] == day
        p[Keys.alertDay] = day
        p[Keys.alertScopes] = (if (sameDay) p[Keys.alertScopes].orEmpty() else emptySet()) + scopes
        p[Keys.alertCount] = (if (sameDay) p[Keys.alertCount] ?: 0 else 0) + count
    }

    suspend fun addRecentSearch(query: String) = store.edit { p ->
        val current = p[Keys.recentSearches]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        val updated = (listOf(query.trim()) + current.filter { !it.equals(query.trim(), ignoreCase = true) }).take(5)
        p[Keys.recentSearches] = updated.joinToString("\n")
    }

    suspend fun clearRecentSearches() = store.edit { it.remove(Keys.recentSearches) }
}
