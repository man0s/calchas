package ceid.katefidis.calchas.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Description
import ceid.katefidis.calchas.surfaces.quietly
import androidx.compose.material.icons.filled.Block
import android.telecom.TelecomManager
import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ceid.katefidis.calchas.BuildConfig
import ceid.katefidis.calchas.R
import ceid.katefidis.calchas.data.Algorithm
import ceid.katefidis.calchas.data.ColorSource
import ceid.katefidis.calchas.data.UserSettings
import ceid.katefidis.calchas.graph
import ceid.katefidis.calchas.ui.components.GroupedItem
import ceid.katefidis.calchas.ui.components.Section
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Settings: appearance, suggestions, sources (each with its disclosure), display, learning and data. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onAppearance: () -> Unit, onPrivacy: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val graph = context.graph
    val s by graph.settings.settings.collectAsStateWithLifecycle(UserSettings())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    fun update(f: (UserSettings) -> UserSettings) = scope.launch { graph.settings.update(f) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    var tick by remember { mutableIntStateOf(0) } // re-reads capabilities after returning from system screens
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val caps = remember(tick) { graph.capabilities }
    var confirmDelete by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var disclosure by remember { mutableStateOf<Int?>(null) }
    val deleted = stringResource(R.string.delete_done)

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    val activityPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        update { it.copy(useActivity = ok) }
        graph.deviceContext.setActivityUpdates(ok)
    }
    val smsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> update { it.copy(useSms = ok) } }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val n = graph.export.write(uri)
            snackbar.showSnackbar(resources.getQuantityString(R.plurals.export_done, n, n))
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { SettingsTopBar(stringResource(R.string.settings), onBack, scroll) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                Section(null) {
                    val source = if (s.colorSource == ColorSource.WALLPAPER) stringResource(R.string.wallpaper_colors) else stringResource(R.string.color_custom_or_preset)
                    SettingRow(0, 1, stringResource(R.string.appearance), "${stringResource(themeModeLabel(s.themeMode))} · $source", Icons.Default.Palette, onClick = onAppearance)
                }
            }
            item {
                Section(stringResource(R.string.suggestions)) {
                    val classic = s.algorithm == Algorithm.CLASSIC
                    val n = if (classic) 5 else 2
                    GroupedItem(0, n) {
                        Column(Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.algorithm), style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(8.dp))
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                Algorithm.entries.forEachIndexed { i, a ->
                                    SegmentedButton(
                                        selected = s.algorithm == a,
                                        onClick = { update { it.copy(algorithm = a) } },
                                        shape = SegmentedButtonDefaults.itemShape(i, Algorithm.entries.size),
                                    ) { Text(stringResource(if (a == Algorithm.ADAPTIVE) R.string.algorithm_adaptive else R.string.algorithm_classic)) }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(if (classic) R.string.algorithm_classic_summary else R.string.algorithm_adaptive_summary),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    SliderRow(1, n, stringResource(R.string.suggestion_count), s.suggestionCount.toString(), s.suggestionCount.toFloat(), 4f..12f, 7) { v ->
                        update { it.copy(suggestionCount = v.toInt()) }
                    }
                    if (classic) {
                        SliderRow(2, n, stringResource(R.string.frequency_window), pluralStringResource(R.plurals.days_value, s.frequencyWindowDays, s.frequencyWindowDays), s.frequencyWindowDays.toFloat(), 1f..60f, 58) { v ->
                            update { it.copy(frequencyWindowDays = v.toInt()) }
                        }
                        SliderRow(3, n, stringResource(R.string.recency_window), pluralStringResource(R.plurals.hours_value, s.recencyWindowHours, s.recencyWindowHours), s.recencyWindowHours.toFloat(), 1f..48f, 46) { v ->
                            update { it.copy(recencyWindowHours = v.toInt()) }
                        }
                        SliderRow(4, n, stringResource(R.string.frequency_weight), "wf %.1f · wr %.1f".format(s.frequencyWeight, 1 - s.frequencyWeight), s.frequencyWeight.toFloat(), 0f..1f, 9) { v ->
                            update { it.copy(frequencyWeight = Math.round(v * 10) / 10.0) }
                        }
                    }
                }
            }
            if (caps.isDefaultDialer) item {
                Section(null) {
                    SettingRow(0, 1, stringResource(R.string.blocked_numbers), stringResource(R.string.blocked_numbers_summary), Icons.Default.Block) {
                        quietly { context.startActivity(context.getSystemService(TelecomManager::class.java).createManageBlockedNumbersIntent()) }
                    }
                }
            }
            item {
                Section(stringResource(R.string.sources)) {
                    val rows = 2 + listOf(BuildConfig.SMS_SOURCE, BuildConfig.ACTIVITY_SOURCE).count { it }
                    var i = 0
                    SettingRow(
                        i++, rows, stringResource(R.string.source_calls),
                        stringResource(if (caps.isDefaultDialer) R.string.default_dialer_yes else R.string.default_dialer_no),
                        Icons.Default.Call, enabled = !caps.isDefaultDialer,
                        onClick = {
                            context.getSystemService(RoleManager::class.java)?.createRequestRoleIntent(RoleManager.ROLE_DIALER)?.let(roleLauncher::launch)
                        },
                    )
                    if (BuildConfig.SMS_SOURCE) {
                        SwitchRow(i++, rows, stringResource(R.string.source_sms), stringResource(R.string.source_sms_summary), s.useSms && caps.sms, Icons.Default.Sms) { on ->
                            if (on && !caps.sms) smsPermission.launch("android.permission.READ_SMS") else update { it.copy(useSms = on) }
                        }
                    }
                    SwitchRow(i++, rows, stringResource(R.string.source_messengers), stringResource(R.string.source_messengers_summary), s.useMessengers && caps.messengerAccess, Icons.AutoMirrored.Filled.Chat) { on ->
                        if (on) disclosure = R.string.disclosure_messengers else update { it.copy(useMessengers = false) }
                    }
                    if (BuildConfig.ACTIVITY_SOURCE) {
                        SwitchRow(i++, rows, stringResource(R.string.source_activity), stringResource(R.string.source_activity_summary), s.useActivity && caps.activityRecognition, Icons.AutoMirrored.Filled.DirectionsWalk) { on ->
                            if (on) disclosure = R.string.disclosure_activity else { update { it.copy(useActivity = false) }; graph.deviceContext.setActivityUpdates(false) }
                        }
                    }
                }
            }
            item {
                Section(stringResource(R.string.display)) {
                    SwitchRow(0, 2, stringResource(R.string.show_photos), null, s.showPhotos, Icons.Default.Face) { v -> update { it.copy(showPhotos = v) } }
                    SettingRow(1, 2, stringResource(R.string.language), stringResource(R.string.language_summary), Icons.Default.Language, enabled = Build.VERSION.SDK_INT >= 33) {
                        if (Build.VERSION.SDK_INT >= 33) context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)))
                    }
                }
            }
            item {
                Section(stringResource(R.string.learning)) {
                    SettingRow(
                        0, 1, pluralStringResource(R.plurals.learning_updates, s.learningUpdates.toInt(), s.learningUpdates.toInt()), stringResource(R.string.learning_reset_summary),
                        Icons.Default.AutoAwesome,
                        trailing = {
                            TextButton(onClick = { update { it.copy(learnedWeights = null, learningUpdates = 0, learnedUntil = Long.MIN_VALUE) } }) { Text(stringResource(R.string.reset)) }
                        },
                    )
                }
            }
            item {
                Section(stringResource(R.string.your_data)) {
                    SettingRow(0, 3, stringResource(R.string.export_data), stringResource(R.string.export_data_summary), Icons.Default.Upload) {
                        exportLauncher.launch("calchas-research-${LocalDate.now()}.zip")
                    }
                    SettingRow(1, 3, stringResource(R.string.delete_data), stringResource(R.string.delete_data_summary), Icons.Default.DeleteForever) { confirmDelete = true }
                    SettingRow(2, 3, stringResource(R.string.privacy_policy), null, Icons.Default.Policy, onClick = onPrivacy)
                }
            }
            item {
                Section(stringResource(R.string.about)) {
                    SettingRow(0, 2, stringResource(R.string.app_name), "${BuildConfig.VERSION_NAME} · ${BuildConfig.FLAVOR}", Icons.Default.Info)
                    SettingRow(1, 2, stringResource(R.string.licenses), icon = Icons.Default.Description) { showLicenses = true }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { androidx.compose.material3.Icon(Icons.Default.RestartAlt, null) },
            title = { Text(stringResource(R.string.delete_data)) },
            text = { Text(stringResource(R.string.delete_data_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { graph.repository.deleteAllData(); snackbar.showSnackbar(deleted) }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (showLicenses) LicensesDialog(onDismiss = { showLicenses = false })

    disclosure?.let { text ->
        AlertDialog(
            onDismissRequest = { disclosure = null },
            title = { Text(stringResource(R.string.disclosure_title)) },
            text = { Text(stringResource(text)) },
            confirmButton = {
                TextButton(onClick = {
                    disclosure = null
                    if (text == R.string.disclosure_messengers) {
                        update { it.copy(useMessengers = true) }
                        if (!caps.messengerAccess) context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    } else {
                        activityPermission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                    }
                }) { Text(stringResource(R.string.agree)) }
            },
            dismissButton = { TextButton(onClick = { disclosure = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** The licences of the libraries in the app, which have to come with it. Read from the assets, as there is no internet. */
@Composable
private fun LicensesDialog(onDismiss: () -> Unit) {
    val assets = LocalContext.current.assets
    val paragraphs = remember { assets.open("third_party_notices.txt").bufferedReader().use { it.readText() }.split("\n\n") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.licenses)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(paragraphs) { Text(it.trim('\n'), style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}
