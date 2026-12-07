package ir.miladmedia.fdplayer.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.miladmedia.fdplayer.BuildConfig
import ir.miladmedia.fdplayer.R
import ir.miladmedia.fdplayer.domain.model.AppThemeMode
import ir.miladmedia.fdplayer.domain.model.CustomPalettes
import ir.miladmedia.fdplayer.domain.model.EqualizerPresetOption
import ir.miladmedia.fdplayer.domain.model.PlayerBackgroundStyle
import ir.miladmedia.fdplayer.service.BluetoothAutoplayService
import ir.miladmedia.fdplayer.ui.components.FirstTimeTipCard
import ir.miladmedia.fdplayer.ui.components.GlassCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showAbout by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }

    val pickBgImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {
            }
            viewModel.setCustomBackgroundImageUri(uri.toString())
        }
    }

    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setPersistentBluetoothEnabled(true)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            FirstTimeTipCard(
                visible = state.showFirstTimeTip,
                tipText = stringResource(R.string.tip_settings),
                onDismiss = { viewModel.dismissTip() }
            )
        }

        // 1. Audio Quality, Volume Boost & Equalizer Presets
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.eq_and_boost_title)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.audio_quality_enhance),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = stringResource(R.string.audio_quality_enhance_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.preferences.audioQualityEnhanceEnabled,
                            onCheckedChange = { viewModel.setAudioQualityEnhance(it) }
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.audio_volume_boost),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "+${state.preferences.audioBoostLevel}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Slider(
                            value = state.preferences.audioBoostLevel.toFloat(),
                            onValueChange = { viewModel.setAudioBoostLevel(it.toInt()) },
                            valueRange = 0f..100f
                        )
                    }

                    Text(
                        text = stringResource(R.string.eq_preset_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val eqOptions = listOf(
                        EqualizerPresetOption.NORMAL to stringResource(R.string.eq_normal),
                        EqualizerPresetOption.BASS_BOOST to stringResource(R.string.eq_bass_boost),
                        EqualizerPresetOption.POP to stringResource(R.string.eq_pop),
                        EqualizerPresetOption.ROCK to stringResource(R.string.eq_rock),
                        EqualizerPresetOption.CLASSICAL to stringResource(R.string.eq_classical),
                        EqualizerPresetOption.VOCAL to stringResource(R.string.eq_vocal),
                        EqualizerPresetOption.CLARITY to stringResource(R.string.eq_clarity)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        eqOptions.forEach { (preset, label) ->
                            FilterChip(
                                selected = state.preferences.equalizerPresetIndex == preset.index,
                                onClick = { viewModel.setEqualizerPreset(preset.index) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // 2. Theme & Player Background
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.theme_section)
                    )

                    val themeOptions = listOf(
                        AppThemeMode.DARK to stringResource(R.string.theme_dark),
                        AppThemeMode.LIGHT to stringResource(R.string.theme_light),
                        AppThemeMode.SYSTEM to stringResource(R.string.theme_system),
                        AppThemeMode.CUSTOM to stringResource(R.string.theme_custom)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        themeOptions.forEach { (mode, label) ->
                            FilterChip(
                                selected = state.preferences.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(label) }
                            )
                        }
                    }

                    if (state.preferences.themeMode == AppThemeMode.CUSTOM) {
                        Text(
                            text = stringResource(R.string.custom_palette_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CustomPalettes.forEach { palette ->
                                val selected = state.preferences.customPaletteIndex == palette.index
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color(palette.primaryHex),
                                                    Color(palette.secondaryHex)
                                                )
                                            )
                                        )
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                Color.White.copy(alpha = 0.4f)
                                            },
                                            shape = CircleShape
                                        )
                                        .clickable { viewModel.setCustomPaletteIndex(palette.index) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = palette.nameEn,
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))

                    SectionHeader(
                        icon = Icons.Rounded.Wallpaper,
                        title = stringResource(R.string.player_bg_title)
                    )

                    val bgOptions = listOf(
                        PlayerBackgroundStyle.LAVA_LAMP to stringResource(R.string.bg_style_lava_lamp),
                        PlayerBackgroundStyle.STATIC_ALBUM_ART to stringResource(R.string.bg_style_static_art),
                        PlayerBackgroundStyle.STATIC_GRADIENT to stringResource(R.string.bg_style_static_gradient),
                        PlayerBackgroundStyle.ANIMATED_WAVES to stringResource(R.string.bg_style_waves),
                        PlayerBackgroundStyle.ANIMATED_AURORA to stringResource(R.string.bg_style_aurora),
                        PlayerBackgroundStyle.ANIMATED_ESLIMI to stringResource(R.string.bg_style_eslimi),
                        PlayerBackgroundStyle.CUSTOM_IMAGE to stringResource(R.string.bg_style_custom_image)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        bgOptions.forEach { (style, label) ->
                            FilterChip(
                                selected = state.preferences.playerBackgroundStyle == style,
                                onClick = {
                                    if (style == PlayerBackgroundStyle.CUSTOM_IMAGE) {
                                        pickBgImageLauncher.launch(arrayOf("image/*"))
                                    } else {
                                        viewModel.setPlayerBackgroundStyle(style)
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // 3. App Language
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        icon = Icons.Rounded.Language,
                        title = stringResource(R.string.language_section)
                    )
                    val languages = listOf(
                        "fa" to stringResource(R.string.lang_fa),
                        "ar" to stringResource(R.string.lang_ar),
                        "en" to stringResource(R.string.lang_en)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        languages.forEach { (tag, label) ->
                            FilterChip(
                                selected = state.preferences.languageTag.startsWith(tag),
                                onClick = { viewModel.setLanguage(tag) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // 4. Ignored Library Folders (if any)
        if (state.preferences.ignoredFolders.isNotEmpty()) {
            item {
                GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            icon = Icons.Rounded.FolderOff,
                            title = stringResource(R.string.ignored_folders_title)
                        )
                        state.preferences.ignoredFolders.sorted().forEach { folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = folder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { viewModel.restoreIgnoredFolder(folder) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Restore,
                                        contentDescription = stringResource(R.string.restore_folder),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Persistent Bluetooth & Battery Settings
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        icon = Icons.Rounded.BluetoothConnected,
                        title = stringResource(R.string.persistent_bt_title)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.persistent_bt_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = state.preferences.persistentBluetoothEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !BluetoothAutoplayService.hasBluetoothConnectPermission(context) &&
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                                ) {
                                    btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    viewModel.setPersistentBluetoothEnabled(enabled)
                                }
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.battery_tip_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Text(
                        text = stringResource(R.string.battery_tip_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                            context.startActivity(intent)
                        }
                    ) {
                        Text(stringResource(R.string.open_battery_settings))
                    }
                }
            }
        }

        // 6. Support, Guide & Diagnostics Log
        item {
            GlassCard(cornerRadius = 22.dp, contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        icon = Icons.Rounded.BugReport,
                        title = stringResource(R.string.log_section)
                    )
                    Text(
                        text = stringResource(R.string.log_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.openLogDialog() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.log_view))
                        }
                        FilledTonalButton(
                            onClick = {
                                viewModel.prepareLogForSharing { text ->
                                    if (text.isBlank()) {
                                        viewModel.openLogDialog()
                                    } else {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "Kook Player log")
                                            putExtra(Intent.EXTRA_TEXT, text)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(
                                                send,
                                                context.getString(R.string.log_share_chooser)
                                            )
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.log_share))
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalButton(
                            onClick = { showAbout = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.about_me))
                        }
                        FilledTonalButton(
                            onClick = { showReport = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.report_bug))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { viewModel.clearLog() }) {
                            Text(stringResource(R.string.log_clear))
                        }
                        Text(
                            text = stringResource(R.string.version_label, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 7. Guide Button + Milad Media Footer Link
        item {
            Button(
                onClick = { viewModel.openGuideDialog() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.HelpOutline, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.guide_button))
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.milad_media_footer),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        textDecoration = TextDecoration.Underline
                    ),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://milad-media.ir")
                            )
                            context.startActivity(intent)
                        }
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
                Text(
                    text = "milad-media.ir • v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }
        }
    }

    if (state.showLogDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.closeLogDialog() },
            title = { Text(stringResource(R.string.log_dialog_title)) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                ) {
                    Text(
                        text = state.logText.ifBlank { stringResource(R.string.log_empty) },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.closeLogDialog() }) {
                    Text(stringResource(R.string.got_it))
                }
            }
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
            title = { Text(stringResource(R.string.about_me)) },
            text = { Text(stringResource(R.string.about_body)) },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showReport) {
        AlertDialog(
            onDismissRequest = { showReport = false },
            icon = { Icon(Icons.Rounded.BugReport, contentDescription = null) },
            title = { Text(stringResource(R.string.report_bug)) },
            text = { Text(stringResource(R.string.report_bug_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReport = false
                        viewModel.prepareLogForSharing { text ->
                            val body = buildString {
                                append("Kook Player v")
                                append(BuildConfig.VERSION_NAME)
                                append("\nDevice: ")
                                append(Build.MANUFACTURER)
                                append(' ')
                                append(Build.MODEL)
                                append(" (SDK ")
                                append(Build.VERSION.SDK_INT)
                                append(")\n\n")
                                append(text.ifBlank { "(no log)" })
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Kook Player bug report")
                                putExtra(Intent.EXTRA_TEXT, body)
                            }
                            context.startActivity(
                                Intent.createChooser(
                                    send,
                                    context.getString(R.string.log_share_chooser)
                                )
                            )
                        }
                    }
                ) {
                    Text(stringResource(R.string.send_log))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReport = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (state.showGuideDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.closeGuideDialog() },
            title = { Text(stringResource(R.string.guide_dialog_title)) },
            text = { Text(stringResource(R.string.guide_dialog_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.closeGuideDialog() }) {
                    Text(stringResource(R.string.got_it))
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(
    icon: ImageVector,
    title: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium
        )
    }
}
