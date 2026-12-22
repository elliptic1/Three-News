package com.tbse.threenews.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tbse.threenews.BuildConfig
import com.tbse.threenews.domain.AmbientSettings
import com.tbse.threenews.domain.CaptionDetail
import com.tbse.threenews.domain.ClockOverlay
import com.tbse.threenews.domain.ImageFraming
import com.tbse.threenews.domain.NewsSource
import com.tbse.threenews.domain.NightDimSchedule
import com.tbse.threenews.domain.ScrimStrength
import com.tbse.threenews.domain.TextSize
import com.tbse.threenews.domain.TransitionStyle
import com.tbse.threenews.ui.NewsUiState
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: NewsUiState,
    onBack: () -> Unit,
    onSelectSource: (NewsSource) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onImmersiveModeChanged: (Boolean) -> Unit,
    onImageFramingChanged: (ImageFraming) -> Unit,
    onKenBurnsChanged: (Boolean) -> Unit,
    onTransitionStyleChanged: (TransitionStyle) -> Unit,
    onCaptionDetailChanged: (CaptionDetail) -> Unit,
    onTextSizeChanged: (TextSize) -> Unit,
    onScrimStrengthChanged: (ScrimStrength) -> Unit,
    onShowPublishedTimeChanged: (Boolean) -> Unit,
    onClockOverlayChanged: (ClockOverlay) -> Unit,
    onRefreshIntervalChanged: (Int) -> Unit,
    onAllowMobileDataChanged: (Boolean) -> Unit,
    onManualRefresh: () -> Unit,
    onNightDimEnabledChanged: (Boolean) -> Unit,
    onNightDimStartHourChanged: (Int) -> Unit,
    onNightDimEndHourChanged: (Int) -> Unit,
    onNightDimOpacityChanged: (Float) -> Unit,
    onResetDefaults: () -> Unit,
) {
    val settings = state.settings
    var showResetDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.settingsError?.let { message ->
                Text(text = message, color = MaterialTheme.colorScheme.error)
            }

            // 1. News Source
            SettingsSectionCard(title = "News Source") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NewsSource.entries.forEach { source ->
                        FilterChip(
                            selected = settings.source == source,
                            onClick = { onSelectSource(source) },
                            label = { Text(source.displayName) },
                        )
                    }
                }
            }

            // 2. Display
            SettingsSectionCard(title = "Display") {
                SwitchRow(
                    title = "Keep screen on",
                    subtitle = "Prevent sleep while displaying ambient headlines",
                    checked = settings.keepScreenOn,
                    onCheckedChange = onKeepScreenOnChanged,
                )
                HorizontalDivider()
                SwitchRow(
                    title = "Full-screen immersive mode",
                    subtitle = "Hide status and navigation bars on the ambient view",
                    checked = settings.immersiveMode,
                    onCheckedChange = onImmersiveModeChanged,
                )
                HorizontalDivider()
                ChoiceRow(
                    title = "Image framing",
                    options = ImageFraming.entries,
                    selected = settings.imageFraming,
                    labelOf = { it.label },
                    onSelect = onImageFramingChanged,
                )
                HorizontalDivider()
                SwitchRow(
                    title = "Subtle Ken Burns motion",
                    subtitle = "Gentle slow zoom and pan across filled story photos",
                    checked = settings.kenBurnsEnabled,
                    onCheckedChange = onKenBurnsChanged,
                )
                HorizontalDivider()
                ChoiceRow(
                    title = "Transition animation",
                    options = TransitionStyle.entries,
                    selected = settings.transitionStyle,
                    labelOf = { it.label },
                    onSelect = onTransitionStyleChanged,
                )
            }

            // 3. Overlay & Readability
            SettingsSectionCard(title = "Overlay & Readability") {
                ChoiceRow(
                    title = "Caption detail",
                    options = CaptionDetail.entries,
                    selected = settings.captionDetail,
                    labelOf = { it.label },
                    onSelect = onCaptionDetailChanged,
                )
                HorizontalDivider()
                ChoiceRow(
                    title = "Text size",
                    options = TextSize.entries,
                    selected = settings.textSize,
                    labelOf = { it.label },
                    onSelect = onTextSizeChanged,
                )
                HorizontalDivider()
                ChoiceRow(
                    title = "Scrim strength",
                    options = ScrimStrength.entries,
                    selected = settings.scrimStrength,
                    labelOf = { it.label },
                    onSelect = onScrimStrengthChanged,
                )
                HorizontalDivider()
                SwitchRow(
                    title = "Show published time",
                    subtitle = "Display relative story age next to headlines",
                    checked = settings.showPublishedTime,
                    onCheckedChange = onShowPublishedTimeChanged,
                )
                HorizontalDivider()
                ChoiceRow(
                    title = "Ambient clock overlay",
                    options = ClockOverlay.entries,
                    selected = settings.clockOverlay,
                    labelOf = { it.label },
                    onSelect = onClockOverlayChanged,
                )
            }

            // 4. Refresh & Data
            SettingsSectionCard(title = "Refresh & Data") {
                ChoiceRow(
                    title = "Foreground refresh interval",
                    options = AmbientSettings.VALID_REFRESH_INTERVALS,
                    selected = settings.refreshIntervalMinutes,
                    labelOf = { "${it}m" },
                    onSelect = onRefreshIntervalChanged,
                )
                HorizontalDivider()
                SwitchRow(
                    title = "Allow mobile data",
                    subtitle = "Fetch headlines over cellular networks as well as Wi-Fi",
                    checked = settings.allowMobileData,
                    onCheckedChange = onAllowMobileDataChanged,
                )
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Last successful update",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        val updatedText = state.lastUpdatedEpochMs?.let {
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
                        } ?: "Not yet updated"
                        Text(
                            text = updatedText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = onManualRefresh,
                        enabled = !state.isRefreshing,
                    ) {
                        Text(if (state.isRefreshing) "Refreshing…" else "Refresh now")
                    }
                }
            }

            // 5. Night Dimming
            SettingsSectionCard(title = "Night Dimming") {
                SwitchRow(
                    title = "Auto-dim at night",
                    subtitle = "Soften the ambient display during scheduled hours",
                    checked = settings.nightDimEnabled,
                    onCheckedChange = onNightDimEnabledChanged,
                )
                if (settings.nightDimEnabled) {
                    HorizontalDivider()
                    HourStepperRow(
                        title = "Start hour",
                        hour = settings.nightDimStartHour,
                        onHourChange = onNightDimStartHourChanged,
                    )
                    HorizontalDivider()
                    HourStepperRow(
                        title = "End hour",
                        hour = settings.nightDimEndHour,
                        onHourChange = onNightDimEndHourChanged,
                    )
                    HorizontalDivider()
                    var opacity by remember(settings.nightDimOpacity) { mutableFloatStateOf(settings.nightDimOpacity) }
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Dim opacity", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "${(opacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = opacity,
                            onValueChange = { opacity = it },
                            onValueChangeFinished = { onNightDimOpacityChanged(opacity) },
                            valueRange = AmbientSettings.MIN_NIGHT_OPACITY..AmbientSettings.MAX_NIGHT_OPACITY,
                        )
                    }
                }
            }

            // 6. About
            SettingsSectionCard(title = "About") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Three News", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = { showResetDialog = true }) {
                        Text("Reset to defaults")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset settings?") },
            text = { Text("Restore all Three News ambient display settings to their defaults.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetDefaults()
                    },
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(labelOf(option)) },
                )
            }
        }
    }
}

@Composable
private fun HourStepperRow(
    title: String,
    hour: Int,
    onHourChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = { onHourChange((hour + 23) % 24) }) {
                Text("−")
            }
            Text(
                text = NightDimSchedule.formatHour(hour),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedButton(onClick = { onHourChange((hour + 1) % 24) }) {
                Text("+")
            }
        }
    }
}
