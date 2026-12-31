// SPDX-FileCopyrightText: 2026 Re.L contributors
// SPDX-License-Identifier: GPL-3.0-or-later
package io.relais.app.ui

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.relais.api.Display
import io.relais.app.AppContainer
import io.relais.app.BuildConfig
import io.relais.app.R
import io.relais.app.container
import io.relais.app.data.AccessCheck
import io.relais.app.data.Settings
import io.relais.app.work.Work
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * "Request an appname" (produit/textes-connect.md): the Appname section of the API's
 * documentation, which always points to ReliefWeb's current form. A form's own address can
 * change, and an app without maintenance could not follow it.
 */
private const val APPNAME_HELP_URL = "https://apidoc.reliefweb.int/#appname"
private const val TERMS_URL = "https://reliefweb.int/terms-conditions"
private val DIGEST_HOURS = listOf(7, 8, 12, 18)

// --- Appname form, shared by M3 and M12 --------------------------------------------------------

@Composable
private fun accessMessage(result: AccessCheck?): String? = when (result) {
    null -> null
    AccessCheck.OK -> stringResource(R.string.access_success)
    AccessCheck.REFUSED -> stringResource(R.string.access_refused)
    AccessCheck.RATE_LIMITED -> stringResource(R.string.state_rate_limited)
    AccessCheck.NO_NETWORK, AccessCheck.OTHER -> stringResource(R.string.access_no_network)
}

/**
 * "Connect to ReliefWeb" (produit/textes-connect.md): the entry of the public APK, which ships
 * without an appname (PLAN.md 0octies). What an appname is, why each reader needs one, the
 * field, and "Continue with headlines only".
 */
@Composable
fun ConnectContent(onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(stringResource(R.string.access_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag("connect_title"))
    Text(stringResource(R.string.access_what), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.access_why), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
    AppnameForm(onSaved = onDone, secondaryLabel = stringResource(R.string.access_headlines_only), onSecondary = onDone)
    Text(stringResource(R.string.access_headlines_note), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
}

/**
 * Asked once after an update to a build without an appname, when this phone has none of its own
 * (an APK with the built-in appname, then the public one): its data stay, and it says so plainly.
 */
@Composable
fun ConnectScreen() {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ConnectContent(onDone = { scope.launch { c.settings.setConnectAsked() } })
    }
}

/** Field for a ReliefWeb appname. The value is checked with one call, then kept only on the phone. */
@Composable
fun AppnameForm(
    onSaved: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    /** "Save" next to the field, in Settings (v0.4); "Check and continue" under it otherwise. */
    inline: Boolean = false,
) {
    // The container is read on "Check and continue" only: the form then draws in a screenshot
    // test, without the app (README, v0.3.1).
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    // Kept across a rotation while the form stays open (review of PR 13).
    var value by rememberSaveable { mutableStateOf("") }
    var showAppname by rememberSaveable { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<AccessCheck?>(null) }

    // The keyboard's action key saves as the button does: nothing waits for another gesture.
    fun submit() {
        if (value.isBlank() || checking) return
        scope.launch {
            val c = context.container
            checking = true
            val check = c.repository.checkAccess(value)
            result = check
            checking = false
            if (check == AccessCheck.OK) {
                c.settings.setUserAppname(value)
                c.repository.userAppname = value.trim()
                value = ""
                showAppname = false
                onSaved()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it; result = null },
                label = { Text(stringResource(R.string.access_field)) },
                supportingText = { Text(accessMessage(result) ?: stringResource(R.string.access_field_help)) },
                isError = result == AccessCheck.REFUSED || result == AccessCheck.RATE_LIMITED,
                singleLine = true,
                visualTransformation = if (showAppname) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showAppname = !showAppname }, modifier = Modifier.testTag("appname_visibility")) {
                        Icon(
                            if (showAppname) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(if (showAppname) R.string.access_hide_appname else R.string.access_show_appname),
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f).testTag("appname_field"),
            )
            if (inline) {
                Button(enabled = value.isNotBlank() && !checking, onClick = ::submit, modifier = Modifier.testTag("appname_save")) {
                    Text(stringResource(R.string.settings_save))
                }
            }
        }
        TextButton(onClick = { safeOpen(uriHandler, APPNAME_HELP_URL) }, modifier = Modifier.testTag("access_request")) {
            Text(stringResource(R.string.access_help_link))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!inline) {
                Button(enabled = value.isNotBlank() && !checking, onClick = ::submit) { Text(stringResource(R.string.access_check)) }
            }
            if (checking) CircularProgressIndicator(Modifier.padding(start = 8.dp))
            if (secondaryLabel != null && onSecondary != null) {
                TextButton(onClick = onSecondary) { Text(secondaryLabel) }
            }
        }
    }
}

// --- M12 Settings ----------------------------------------------------------------------------

data class SettingsState(
    val settings: Settings = Settings(),
    val followedCount: Int = 0,
    val pdfCount: Int = 0,
    val pdfBytes: Long = 0,
    val savedIds: Set<Long> = emptySet(),
)

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val state: StateFlow<SettingsState> = combine(
        c.settings.flow, c.dao.observeFollowed(), c.dao.observePdfs(), c.dao.observeSaved(),
    ) { s, followed, pdfs, saved ->
        SettingsState(s, followed.size, pdfs.size, pdfs.sumOf { it.bytes }, saved.map { it.reading.reportId }.toSet())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    val hasBuiltIn = c.repository.hasBuiltInAccess

    suspend fun check(): AccessCheck = c.repository.checkAccess()

    fun removeOwn() = viewModelScope.launch {
        c.settings.setUserAppname(null)
        c.repository.userAppname = null
    }

    fun setDigest(context: android.content.Context, enabled: Boolean, hour: Int, minute: Int) = viewModelScope.launch {
        c.settings.setDigest(enabled, hour, minute)
        Work.scheduleDigest(context, enabled, hour, minute)
    }

    suspend fun historyToRemove(days: Int): Int = c.repository.historyOlderThan(days)

    /** The keep applies at once: History loses what is older right away (Produit, 14/11). */
    fun setHistoryDays(days: Int) = viewModelScope.launch {
        c.settings.setHistoryDays(days)
        c.repository.expireHistoryOlderThan(days)
    }
    fun setReadingSize(index: Int) = viewModelScope.launch { c.settings.setReadingSize(index) }
    fun setLoadImages(mode: io.relais.app.data.LoadImages) = viewModelScope.launch { c.settings.setLoadImages(mode.name) }
    fun setDisplay(d: DisplaySize) = viewModelScope.launch { c.settings.setDisplay(d.name, d.reportStep.ordinal) }
    fun setAlerts(on: Boolean) = viewModelScope.launch { c.settings.setAlerts(on) }
    fun setUpdateCheck(on: Boolean) = viewModelScope.launch { c.settings.setUpdateCheck(on) }

    /** "Check now" (founder, 16/11) and its result, kept by the app while it runs. */
    val manualCheck = c.updateCheck.manual

    /** The stored release when it asks this version to update, shown under "Check now". */
    fun pleaseUpdate(s: io.relais.app.data.Settings) = c.updateCheck.pleaseUpdate(s)

    /** A result of Check now older than a few minutes goes (review of PR 44). */
    fun forgetOldCheck() = c.updateCheck.forgetOldResult()

    /** In the app's scope: leaving Settings does not cancel the check, its result waits there. */
    fun checkNow() {
        c.scope.launch { runCatching { c.updateCheck.checkNow() } }
    }

    /** "Appearance": saved, then given to Android for the launch window (Android 12 and later). */
    fun setAppearance(appearance: io.relais.app.data.Appearance) = viewModelScope.launch { c.setAppearance(appearance) }
    fun setPalette(palette: io.relais.app.data.ColorPalette) = viewModelScope.launch { c.settings.setPalette(palette) }
    fun setHighContrast(on: Boolean) = viewModelScope.launch { c.settings.setHighContrast(on) }
    fun setSansReading(on: Boolean) = viewModelScope.launch { c.settings.setSansReading(on) }
    fun clearHistory() = viewModelScope.launch { c.repository.clearHistory() }

    /** The Library as a file: its name and its JSON (lot 3). */
    suspend fun backup(): Pair<String, String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val now = System.currentTimeMillis()
        io.relais.app.data.LibraryBackupFormat.fileName(now) to io.relais.app.data.LibraryBackupFormat.encode(c.libraryBackup.export(now))
    }

    /** Merges the file, with History kept as long as the phone keeps it. */
    suspend fun restore(backup: io.relais.app.data.LibraryBackup) =
        c.libraryBackup.restore(backup, System.currentTimeMillis(), c.settings.current().historyDays)
    fun deletePdfs(keep: Set<Long>) = viewModelScope.launch { c.pdfs.deleteAll(keep) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(nav: Nav) {
    val context = LocalContext.current
    val vm = viewModel { SettingsViewModel(context.container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state.settings
    val scope = rememberCoroutineScope()
    var checkResult by remember { mutableStateOf<AccessCheck?>(null) }
    var checking by remember { mutableStateOf(false) }
    var editingAppname by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val appnameSaved = stringResource(R.string.settings_appname_saved)
    val infoCopied = stringResource(R.string.about_info_copied)
    val infoClipLabel = stringResource(R.string.about_copy_info)
    // A backup file picked for a restore, waiting for its confirmation.
    var pendingRestore by remember { mutableStateOf<io.relais.app.data.LibraryBackup?>(null) }
    val notBackup = stringResource(R.string.restore_not_backup)
    val newerBackup = stringResource(R.string.restore_newer)
    val tooLargeBackup = stringResource(R.string.restore_too_large)
    val restored = stringResource(R.string.restore_done)
    val failed = stringResource(R.string.state_error)
    val backupChooser = stringResource(R.string.settings_backup)
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            // Reading and parsing off the main thread (review of PR 17).
            val parsed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                readBackupFile(context, uri)?.let { io.relais.app.data.LibraryBackupFormat.parse(it) }
                    ?: io.relais.app.data.LibraryBackupFormat.Parsed.NotBackup
            }
            when (parsed) {
                is io.relais.app.data.LibraryBackupFormat.Parsed.Ok -> pendingRestore = parsed.backup
                io.relais.app.data.LibraryBackupFormat.Parsed.Newer -> snackbar.showSnackbar(newerBackup)
                io.relais.app.data.LibraryBackupFormat.Parsed.NotBackup -> snackbar.showSnackbar(notBackup)
                io.relais.app.data.LibraryBackupFormat.Parsed.TooLarge -> snackbar.showSnackbar(tooLargeBackup)
            }
        }
    }
    var confirmClear by remember { mutableStateOf(false) }
    // The keep asked for, the reports it removes, and its label ("90 days", "1 year").
    var shortenHistory by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    var showWhatsNew by remember { mutableStateOf<WhatsNew.Release?>(null) }
    var confirmPdfs by remember { mutableStateOf(false) }
    val manualCheck by vm.manualCheck.collectAsStateWithLifecycle()
    // Each time Settings comes on screen, a stale result of Check now goes; a rotation keeps it.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { vm.forgetOldCheck() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.setDigest(context, true, s.digestHour, s.digestMinute)
    }
    val alertPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.setAlerts(true)
    }

    fun enableDigest(hour: Int, minute: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Work.canNotify(context)) {
            vm.setDigest(context, false, hour, minute)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.setDigest(context, true, hour, minute)
        }
    }

    // Every setting applies as soon as it changes (the founder, 14/11): switches, chips and
    // sizes write at once; the appname saves from its button or the keyboard's key.
    ScreenScaffold(title = stringResource(R.string.settings_title), onBack = { nav.back() }, snackbarHostState = snackbar) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionHeader(stringResource(R.string.settings_access))
            val accessLabel = when {
                s.userAppname != null -> stringResource(R.string.settings_own)
                vm.hasBuiltIn -> stringResource(R.string.settings_builtin)
                else -> stringResource(R.string.settings_none)
            }
            SettingText(accessLabel)
            accessMessage(checkResult)?.let { SettingText(it, secondary = true) }
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    enabled = !checking && (s.userAppname != null || vm.hasBuiltIn),
                    onClick = { scope.launch { checking = true; checkResult = vm.check(); checking = false } },
                ) { Text(stringResource(R.string.settings_check)) }
                if (checking) CircularProgressIndicator(Modifier.padding(start = 8.dp))
            }
            TextButton(onClick = { editingAppname = !editingAppname }, modifier = Modifier.padding(horizontal = 8.dp).testTag("settings_use_own")) {
                Text(stringResource(R.string.settings_use_own))
            }
            if (editingAppname) {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    AppnameForm(
                        onSaved = {
                            editingAppname = false
                            checkResult = AccessCheck.OK
                            scope.launch { snackbar.showSnackbar(appnameSaved) }
                        },
                        inline = true,
                    )
                }
            }
            if (s.userAppname != null) {
                TextButton(onClick = { vm.removeOwn(); checkResult = null }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.settings_remove_own))
                }
            }
            HorizontalDivider()

            // No Countries section since v0.4: Following > Manage has them, with crises and
            // organizations (revue-densite-v0.3.md, change 12).
            SectionHeader(stringResource(R.string.settings_digest))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.settings_digest_around, "%02d:%02d".format(s.digestHour, s.digestMinute)),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = s.digestEnabled, onCheckedChange = { on ->
                    if (on) enableDigest(s.digestHour, s.digestMinute) else vm.setDigest(context, false, s.digestHour, s.digestMinute)
                })
            }
            // The hours only while the summary is on (change 12).
            if (s.digestEnabled) FlowRow(Modifier.padding(horizontal = 16.dp).testTag("digest_hours"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DIGEST_HOURS.forEach { hour ->
                    FilterChip(
                        selected = s.digestHour == hour && s.digestMinute == 0,
                        onClick = { enableDigest(hour, 0) },
                        label = { Text("%02d:00".format(hour)) },
                    )
                }
                FilterChip(
                    selected = s.digestHour !in DIGEST_HOURS || s.digestMinute != 0,
                    onClick = {
                        TimePickerDialog(context, { _, h, m -> enableDigest(h, m) }, s.digestHour, s.digestMinute, true).show()
                    },
                    label = { Text(stringResource(R.string.digest_other_time)) },
                )
            }
            // Optional alerts (passe-v0.2.md 6): off by default, on their own Android channel.
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_alerts), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(
                    checked = s.alerts,
                    onCheckedChange = { on ->
                        if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Work.canNotify(context)) {
                            alertPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            vm.setAlerts(on)
                        }
                    },
                    modifier = Modifier.testTag("alerts_switch"),
                )
            }
            SettingText(stringResource(R.string.settings_alerts_help), secondary = true)
            HorizontalDivider(Modifier.padding(top = 8.dp))

            SectionHeader(stringResource(R.string.settings_reading))
            AppearanceChoice(io.relais.app.data.Appearance.of(s.appearance), onChoose = vm::setAppearance)
            PaletteChoice(
                current = io.relais.app.data.ColorPalette.of(s.palette),
                darkTheme = LocalDarkTheme.current,
                highContrast = s.highContrast,
                onChoose = vm::setPalette,
            )
            // "Display" for the whole app, then the report text (theme-compose.md 12.6).
            TextSizeControl(
                s.readingSize,
                sample = null,
                onChange = vm::setReadingSize,
                // The margin of Appearance above, so that the three titles line up.
                modifier = Modifier.padding(horizontal = Space.screen, vertical = 8.dp),
                onDisplay = vm::setDisplay,
                preview = true,
            )
            // "Load images" (lot 3, C): the photos of the headlines and the images of reports.
            SettingText(stringResource(R.string.settings_load_images))
            FlowRow(Modifier.padding(horizontal = 16.dp).testTag("load_images"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val mode = io.relais.app.data.LoadImages.of(s.loadImages)
                listOf(
                    io.relais.app.data.LoadImages.ALWAYS to R.string.load_images_always,
                    io.relais.app.data.LoadImages.WIFI to R.string.load_images_wifi,
                    io.relais.app.data.LoadImages.NEVER to R.string.load_images_never,
                ).forEach { (m, label) ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { vm.setLoadImages(m) },
                        label = { Text(stringResource(label)) },
                        modifier = Modifier.testTag("load_images_" + m.name.lowercase()),
                    )
                }
            }
            // ReliefWeb links (17/11): Android opens them in Re.L only once the reader allows it.
            OpenLinksSetting()
            HorizontalDivider(Modifier.padding(top = 8.dp))

            AccessibilitySection(
                highContrast = s.highContrast,
                onHighContrast = vm::setHighContrast,
                sansReading = s.sansReading,
                onSansReading = vm::setSansReading,
                onOpenAndroidSettings = {
                    runCatching {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                },
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))

            SectionHeader(stringResource(R.string.settings_library))
            SettingText(stringResource(R.string.settings_keep_history))
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(90 to R.string.keep_90, 365 to R.string.keep_365, -1 to R.string.keep_forever).forEach { (days, label) ->
                    FilterChip(selected = s.historyDays == days, onClick = {
                        // A shorter keep that removes reports asks first, with their number.
                        scope.launch {
                            val removed = vm.historyToRemove(days)
                            if (removed > 0) shortenHistory = Triple(days, removed, label) else vm.setHistoryDays(days)
                        }
                    }, label = { Text(stringResource(label)) }, modifier = Modifier.testTag("keep_history_$days"))
                }
            }
            TextButton(onClick = { confirmClear = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(R.string.settings_clear_history))
            }
            // The Library in one file, for a new phone (lot 3): shared where the reader chooses.
            TextButton(
                onClick = {
                    scope.launch {
                        runCatching {
                            val (name, json) = vm.backup()
                            shareBackup(context, name, json, backupChooser)
                        }.onFailure { snackbar.showSnackbar(failed) }
                    }
                },
                modifier = Modifier.padding(horizontal = 8.dp).testTag("library_backup"),
            ) { Text(stringResource(R.string.settings_backup)) }
            SettingText(stringResource(R.string.settings_backup_note), secondary = true)
            TextButton(
                onClick = { pickBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.padding(horizontal = 8.dp).testTag("library_restore"),
            ) { Text(stringResource(R.string.settings_restore)) }
            HorizontalDivider()

            SectionHeader(stringResource(R.string.settings_storage))
            // The space the PDFs take, their cap and the Wi-Fi preload (ui/PdfStorage.kt).
            PdfStorageSection()
            TextButton(
                enabled = state.pdfCount > 0,
                onClick = { confirmPdfs = true },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) { Text(stringResource(R.string.settings_delete_pdfs)) }
            HorizontalDivider()

            AboutSection(
                onLicences = nav::licences,
                onWhatsNew = { showWhatsNew = it },
                // An F-Droid build has no check, so no switch and no "Check now" (UPDATE_CHECK).
                updateCheck = s.updateCheck.takeIf { BuildConfig.UPDATE_CHECK },
                onUpdateCheck = vm::setUpdateCheck,
                checkNow = manualCheck.takeIf { BuildConfig.UPDATE_CHECK },
                onCheckNow = vm::checkNow,
                onTour = nav::tour,
                pleaseUpdate = vm.pleaseUpdate(s),
                onCopyInfo = { info ->
                    copyText(context, infoClipLabel, info)
                    scope.launch { snackbar.showSnackbar(infoCopied) }
                },
            )
        }
    }

    showWhatsNew?.let { release -> WhatsNewSheet(release, onDismiss = { showWhatsNew = null }) }

    pendingRestore?.let { backup ->
        val n = backup.counts(System.currentTimeMillis(), s.historyDays)
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.restore_title)) },
            text = {
                Text(
                    if (n.folders > 0) {
                        pluralStringResource(R.plurals.restore_text_folders, n.folders, n.saved, n.history, n.highlights, n.followed, n.folders)
                    } else {
                        stringResource(R.string.restore_text, n.saved, n.history, n.highlights, n.followed)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    scope.launch {
                        val done = runCatching { vm.restore(backup) }.isSuccess
                        snackbar.showSnackbar(if (done) restored else failed)
                    }
                }, modifier = Modifier.testTag("restore_confirm")) { Text(stringResource(R.string.restore_action)) }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text(stringResource(R.string.report_cancel)) } },
        )
    }
    shortenHistory?.let { (days, removed, label) ->
        AlertDialog(
            onDismissRequest = { shortenHistory = null },
            text = { Text(pluralStringResource(R.plurals.settings_history_shorten, removed, removed, stringResource(label).lowercase())) },
            confirmButton = {
                TextButton(onClick = { vm.setHistoryDays(days); shortenHistory = null }, modifier = Modifier.testTag("keep_history_confirm")) {
                    Text(stringResource(R.string.settings_remove))
                }
            },
            dismissButton = { TextButton(onClick = { shortenHistory = null }) { Text(stringResource(R.string.report_cancel)) } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            text = { Text(stringResource(R.string.settings_clear_history_confirm)) },
            confirmButton = {
                TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text(stringResource(R.string.settings_clear_history)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.report_cancel)) } },
        )
    }
    if (confirmPdfs) {
        AlertDialog(
            onDismissRequest = { confirmPdfs = false },
            text = { Text(stringResource(R.string.settings_delete_pdfs_confirm, state.pdfCount, Display.size(state.pdfBytes) ?: "0 KB")) },
            confirmButton = {
                TextButton(onClick = { vm.deletePdfs(state.savedIds); confirmPdfs = false }) { Text(stringResource(R.string.settings_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmPdfs = false }) { Text(stringResource(R.string.report_cancel)) } },
        )
    }
}

/**
 * Settings > Accessibility: high contrast (WCAG AAA + non-color cues for color blindness and low
 * vision), sans-serif reading text, and a shortcut to Android's own accessibility settings.
 */
@Composable
fun AccessibilitySection(
    highContrast: Boolean,
    onHighContrast: (Boolean) -> Unit,
    sansReading: Boolean,
    onSansReading: (Boolean) -> Unit,
    onOpenAndroidSettings: (() -> Unit)? = null,
) {
    SectionHeader(stringResource(R.string.settings_accessibility))
    Row(
        Modifier.fillMaxWidth()
            .toggleable(
                value = highContrast,
                role = Role.Switch,
                onValueChange = onHighContrast,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("a11y_high_contrast"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.a11y_high_contrast), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = highContrast, onCheckedChange = null)
    }
    SettingText(stringResource(R.string.a11y_high_contrast_help), secondary = true)
    Row(
        Modifier.fillMaxWidth()
            .toggleable(
                value = sansReading,
                role = Role.Switch,
                onValueChange = onSansReading,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("a11y_sans_reading"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.a11y_sans_reading), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = sansReading, onCheckedChange = null)
    }
    SettingText(stringResource(R.string.a11y_sans_reading_help), secondary = true)
    SettingText(stringResource(R.string.a11y_system_note), secondary = true)
    if (onOpenAndroidSettings != null) {
        TextButton(
            onClick = onOpenAndroidSettings,
            modifier = Modifier.padding(horizontal = 8.dp).testTag("a11y_system_settings"),
        ) {
            Text(stringResource(R.string.a11y_open_android))
        }
    }
}

/**
 * One line for bug reports (Settings > About > Copy app info): app version, Android release and
 * phone model. Never includes the appname, followed items or any personal data.
 */
internal fun appInfoLine(
    versionName: String = BuildConfig.VERSION_NAME,
    versionCode: Int = BuildConfig.VERSION_CODE,
    androidRelease: String = Build.VERSION.RELEASE.orEmpty(),
    sdkInt: Int = Build.VERSION.SDK_INT,
    manufacturer: String = Build.MANUFACTURER.orEmpty(),
    model: String = Build.MODEL.orEmpty(),
): String {
    val brand = manufacturer.trim()
    val dev = model.trim()
    val device = when {
        brand.isEmpty() -> dev
        dev.isEmpty() -> brand
        dev.startsWith(brand, ignoreCase = true) -> dev
        else -> "$brand $dev"
    }
    return listOfNotNull(
        "Re.L $versionName ($versionCode)",
        "Android ${androidRelease.ifBlank { "?" }} (API $sdkInt)",
        device.takeIf { it.isNotEmpty() },
    ).joinToString(" · ")
}

/**
 * Settings > About Re.L: what's new, what the app is, its licences and links, its version,
 * "Check now" ([checkNow], its state; null when the build has no check) and "Check for new
 * versions" ([updateCheck], null when the build has no check), then how to say thanks or report
 * something, on GitHub (no server, no tracking).
 */
@Composable
fun AboutSection(
    onLicences: () -> Unit,
    onWhatsNew: (WhatsNew.Release) -> Unit,
    updateCheck: Boolean? = null,
    onUpdateCheck: (Boolean) -> Unit = {},
    checkNow: io.relais.app.data.ManualCheck? = null,
    onCheckNow: () -> Unit = {},
    onOpen: (String) -> Unit = rememberReleaseOpener(),
    onTour: (() -> Unit)? = null,
    pleaseUpdate: io.relais.app.data.LatestRelease? = null,
    onCopyInfo: ((String) -> Unit)? = null,
) {
    val uriHandler = LocalUriHandler.current
    SectionHeader(stringResource(R.string.settings_about))
    // "What's new" (theme-compose.md 13.4): the lines of the latest version that has some.
    WhatsNew.latest(BuildConfig.VERSION_CODE)?.let { release ->
        Column(
            Modifier.fillMaxWidth().clickable { onWhatsNew(release) }
                .padding(horizontal = 16.dp, vertical = 8.dp).testTag("settings_whats_new"),
        ) {
            Text(stringResource(R.string.whats_new_title), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.whats_new_version, release.label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    SettingText(stringResource(R.string.settings_about_text))
    // The first launch tour again (issue 37); back to Settings at its end.
    if (onTour != null) {
        TextButton(onClick = onTour, modifier = Modifier.padding(horizontal = 8.dp).testTag("settings_tour")) {
            Text(stringResource(R.string.settings_show_tour))
        }
    }
    // T19: the licences always; the source code and feedback once their link exists.
    TextButton(onClick = onLicences, modifier = Modifier.padding(horizontal = 8.dp).testTag("settings_licences")) {
        Text(stringResource(R.string.licences_title))
    }
    if (BuildConfig.SOURCE_URL.isNotBlank()) {
        TextButton(onClick = { safeOpen(uriHandler, BuildConfig.SOURCE_URL) }, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(stringResource(R.string.about_source_code))
        }
    }
    if (BuildConfig.FEEDBACK_URL.isNotBlank()) {
        TextButton(onClick = { safeOpen(uriHandler, BuildConfig.FEEDBACK_URL) }, modifier = Modifier.padding(horizontal = 8.dp).testTag("settings_feedback")) {
            Text(stringResource(R.string.about_send_feedback))
        }
    }
    TextButton(onClick = { safeOpen(uriHandler, TERMS_URL) }, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(stringResource(R.string.settings_terms))
    }
    SettingText(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), secondary = true)
    if (onCopyInfo != null) {
        TextButton(
            onClick = { onCopyInfo(appInfoLine()) },
            modifier = Modifier.padding(horizontal = 8.dp).testTag("about_copy_info"),
        ) { Text(stringResource(R.string.about_copy_info)) }
    }
    // A tap is an explicit request: it works with the switch off too (founder, 16/11).
    if (checkNow != null) {
        CheckNow(checkNow, onCheckNow, onOpen, standing = pleaseUpdate)
        SettingText(stringResource(R.string.update_check_now_help), secondary = true)
    }
    if (updateCheck != null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_update_check), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = updateCheck, onCheckedChange = onUpdateCheck, modifier = Modifier.testTag("update_check_switch"))
        }
        SettingText(stringResource(R.string.settings_update_check_help), secondary = true)
    }
    // The founder's request (v0.3.1): a way to say thanks and to give feedback without a server
    // or any tracking. A star and an issue on GitHub; nothing that opens by itself, no reminder.
    SettingText(stringResource(R.string.about_made_with), secondary = true)
    if (BuildConfig.SOURCE_URL.isNotBlank()) {
        TextButton(onClick = { safeOpen(uriHandler, BuildConfig.SOURCE_URL) }, modifier = Modifier.padding(horizontal = 8.dp).testTag("about_star")) {
            Text(stringResource(R.string.about_star))
        }
    }
    if (BuildConfig.ISSUES_URL.isNotBlank()) {
        TextButton(onClick = { safeOpen(uriHandler, BuildConfig.ISSUES_URL) }, modifier = Modifier.padding(horizontal = 8.dp).testTag("about_issue")) {
            Text(stringResource(R.string.about_open_issue))
        }
    }
}

/**
 * "Appearance" (v0.6): follow the phone, or always light, or always dark. Applies at once. The
 * same title and segmented control as "Display" and "Report text" below it. Also on the welcome
 * screen (16/11), with [inset] 0 since that screen has its own margins.
 */
@Composable
internal fun AppearanceChoice(
    current: io.relais.app.data.Appearance,
    inset: androidx.compose.ui.unit.Dp = Space.screen,
    onChoose: (io.relais.app.data.Appearance) -> Unit,
) {
    Text(
        stringResource(R.string.settings_appearance),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(horizontal = inset).padding(top = Space.s, bottom = Space.m),
    )
    SegmentedChoice(
        options = io.relais.app.data.Appearance.entries,
        selected = current,
        label = {
            stringResource(
                when (it) {
                    io.relais.app.data.Appearance.SYSTEM -> R.string.appearance_system
                    io.relais.app.data.Appearance.LIGHT -> R.string.appearance_light
                    io.relais.app.data.Appearance.DARK -> R.string.appearance_dark
                },
            )
        },
        onSelect = onChoose,
        modifier = Modifier.padding(horizontal = inset).testTag("appearance"),
        optionTag = { "appearance_" + it.name.lowercase() },
    )
}

/**
 * Optional colour palettes (v0.9, Settings > Reading): Default (A2 news), Paper (DA Direction A,
 * Edition), Atlas (DA Direction C, Atlas), and Field (DA Direction B, Field log). Each pill previews
 * the palette's paper and accent in the active light/dark mode and carries a check + crisp border
 * when active. High Contrast in Accessibility takes precedence when enabled.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaletteChoice(
    current: io.relais.app.data.ColorPalette,
    darkTheme: Boolean,
    highContrast: Boolean,
    inset: androidx.compose.ui.unit.Dp = Space.screen,
    onChoose: (io.relais.app.data.ColorPalette) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Text(
        stringResource(R.string.settings_palette),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(horizontal = inset).padding(top = Space.m, bottom = Space.m),
    )
    FlowRow(
        Modifier.padding(horizontal = inset).selectableGroup().testTag("palette_choice"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        io.relais.app.data.ColorPalette.entries.forEach { palette ->
            val selected = palette == current
            val preview = colorSchemeFor(palette, darkTheme = darkTheme, highContrast = false)
            val label = stringResource(
                when (palette) {
                    io.relais.app.data.ColorPalette.DEFAULT -> R.string.palette_default
                    io.relais.app.data.ColorPalette.PAPER -> R.string.palette_paper
                    io.relais.app.data.ColorPalette.ATLAS -> R.string.palette_atlas
                    io.relais.app.data.ColorPalette.FIELD -> R.string.palette_field
                },
            )
            Surface(
                shape = CircleShape,
                color = if (selected) cs.primaryContainer else Color.Transparent,
                border = if (selected) BorderStroke(if (highContrast) 2.dp else 1.5.dp, cs.primary) else BorderStroke(1.dp, cs.outline),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onChoose(palette) })
                    .testTag("palette_" + palette.name.lowercase()),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        Modifier.size(18.dp).clip(CircleShape).border(1.dp, cs.outline, CircleShape),
                    ) {
                        Box(Modifier.weight(1f).fillMaxHeight().background(preview.background))
                        Box(Modifier.weight(1f).fillMaxHeight().background(preview.primary))
                    }
                    if (selected) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (selected) cs.onPrimaryContainer else cs.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
    if (highContrast) {
        SettingText(
            stringResource(R.string.palette_high_contrast_note),
            secondary = true,
            modifier = Modifier.testTag("palette_hc_note"),
        )
    }
}

/**
 * "Open ReliefWeb links in Re.L" (17/11). Re.L does not own reliefweb.int. From Android 12, its
 * links go to the browser until the reader adds reliefweb.int in Re.L's "Open by default"
 * settings, which the button opens. Before Android 12, Android asks at the link which app opens
 * it, with no setting to turn on: text only, no button (review of PR 47).
 */
@Composable
internal fun OpenLinksSetting(sdk: Int = android.os.Build.VERSION.SDK_INT) {
    val context = LocalContext.current
    if (sdk >= android.os.Build.VERSION_CODES.S) {
        TextButton(
            onClick = { openLinkSettings(context) },
            modifier = Modifier.padding(horizontal = 8.dp).padding(top = 8.dp).testTag("settings_open_links"),
        ) { Text(stringResource(R.string.settings_open_links)) }
        SettingText(stringResource(R.string.settings_open_links_help), secondary = true)
    } else {
        SettingText(stringResource(R.string.settings_open_links))
        SettingText(stringResource(R.string.settings_open_links_help_before_12), secondary = true)
    }
}

/** Android 12 and later: Re.L's "Open by default" screen, or its app info if that one is missing. */
private fun openLinkSettings(context: android.content.Context) {
    val app = android.net.Uri.parse("package:" + context.packageName)
    val byDefault = android.content.Intent(android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, app)
    val details = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
    runCatching { context.startActivity(byDefault) }.onFailure { runCatching { context.startActivity(details) } }
}

@Composable
private fun SettingText(text: String, secondary: Boolean = false, modifier: Modifier = Modifier) {
    Text(
        text,
        style = if (secondary) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
        color = if (secondary) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

// --- M1 to M4: first launch --------------------------------------------------------------------

/**
 * The welcome screen: what Re.L is, then "Appearance" (founder, 16/11), the control of Settings >
 * Reading, System by default, applied and saved at once, no confirmation. The text and the choice
 * are centred and scroll when they don't fit (360 x 640 dp, text at 200 %); "Get started" stays at
 * the bottom, always on screen.
 */
@Composable
internal fun WelcomeStep(
    appearance: io.relais.app.data.Appearance,
    onAppearance: (io.relais.app.data.Appearance) -> Unit,
    onContinue: () -> Unit,
) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp).testTag("welcome")) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val room = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .heightIn(min = room).padding(vertical = 24.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.welcome_text), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.welcome_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                AppearanceChoice(appearance, inset = 0.dp, onChoose = onAppearance)
            }
        }
        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp).testTag("welcome_continue"),
        ) { Text(stringResource(R.string.welcome_button)) }
    }
}

private enum class Step { WELCOME, COUNTRIES, ACCESS, DIGEST }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingFlow() {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    var hour by rememberSaveable { mutableStateOf(8) }
    var minute by rememberSaveable { mutableStateOf(0) }
    var refused by rememberSaveable { mutableStateOf(false) }

    fun finish(digest: Boolean) {
        scope.launch {
            c.settings.setDigest(digest, hour, minute)
            Work.scheduleDigest(context, digest, hour, minute)
            c.settings.setOnboardingDone()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) finish(true) else refused = true
    }

    // Without an appname, "Connect to ReliefWeb" comes before the countries: the reader learns
    // what an appname opens before choosing what to follow (first launch review, 13/11).
    fun afterWelcome() {
        step = if (c.repository.hasAccess) Step.COUNTRIES else Step.ACCESS
    }

    fun afterCountries() {
        step = Step.DIGEST
    }

    // The appearance the app is drawn with (AppContainer.appearance, read from the settings store
    // at launch): what the welcome screen shows is what is saved, so a rotation or a stop of the
    // app in the middle keeps it, without a frame of System first (review of PR 44), and Settings
    // shows it afterwards.
    val appearance by c.appearance.collectAsStateWithLifecycle()

    when (step) {
        Step.WELCOME -> WelcomeStep(
            appearance = appearance,
            onAppearance = { scope.launch { c.setAppearance(it) } },
            onContinue = ::afterWelcome,
        )

        Step.COUNTRIES -> Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            PickCountriesScreen(onDone = ::afterCountries, onboarding = true, onSkip = ::afterCountries)
        }

        Step.ACCESS -> Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ConnectContent(onDone = { step = Step.COUNTRIES })
        }

        Step.DIGEST -> Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(R.string.digest_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.digest_text), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DIGEST_HOURS.forEach { h ->
                    FilterChip(selected = hour == h && minute == 0, onClick = { hour = h; minute = 0 }, label = { Text("%02d:00".format(h)) })
                }
                FilterChip(
                    selected = hour !in DIGEST_HOURS || minute != 0,
                    onClick = { TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show() },
                    label = { Text(stringResource(R.string.digest_other_time)) },
                )
            }
            if (refused) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.digest_refused), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = {
                    if (refused) {
                        finish(false)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Work.canNotify(context)) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        finish(true)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (refused) R.string.pick_continue else R.string.digest_turn_on)) }
            TextButton(onClick = { finish(false) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.digest_not_now)) }
        }
    }
}

/** The text of a picked file, or null when it cannot be read or is far larger than a backup. */
private suspend fun readBackupFile(context: android.content.Context, uri: android.net.Uri): String? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                // Read in steps up to the limit (readNBytes needs Android 13).
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > io.relais.app.data.LibraryBackupFormat.MAX_BYTES) return@use null
                }
                out.toString(Charsets.UTF_8.name())
            }
        }.getOrNull()
    }

/** Writes the backup in the app's cache, off the main thread, then opens Android's share menu on it. */
private suspend fun shareBackup(context: android.content.Context, fileName: String, json: String, title: String) {
    val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        java.io.File(dir, fileName).apply { writeText(json) }
    }
    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/json")
        .putExtra(android.content.Intent.EXTRA_SUBJECT, fileName)
        .putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(fileName, uri)
    context.startActivity(android.content.Intent.createChooser(send, title))
}
