package com.aistudio.sentinelshield.prosec.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sentinelshield.prosec.audio.AudioPreferences
import com.aistudio.sentinelshield.prosec.audio.SentinelSoundEffect
import com.aistudio.sentinelshield.prosec.ui.components.TacticalCard
import com.aistudio.sentinelshield.prosec.ui.theme.*

@Composable
fun AudioSettingsScreen(
    prefs: AudioPreferences,
    onUpdatePrefs: (AudioPreferences) -> Unit,
    onTestSound: (SentinelSoundEffect) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("audio_settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "AUDIO & ALERT SYSTEM",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = PhosphorPrimary
                        )
                        Text(
                            text = "Tactical SoundPool, voice synthesis & haptic telemetry engine",
                            fontSize = 11.sp,
                            color = TextMuted,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    Button(
                        onClick = onResetDefaults,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PhosphorSurfaceElevated,
                            contentColor = PhosphorPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("audio_reset_defaults_btn")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("RESET", fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily)
                    }
                }
            }

            // 1. Master Audio & Volume Card
            item {
                TacticalCard(title = "MASTER AUDIO ENGINE", icon = Icons.Default.VolumeUp) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Master Sound Output",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PhosphorTextPrimary
                                )
                                Text(
                                    text = "Global toggle for low-latency synthesized audio effects",
                                    fontSize = 11.sp,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = prefs.masterAudioEnabled,
                                onCheckedChange = { onUpdatePrefs(prefs.copy(masterAudioEnabled = it)) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PhosphorPrimary,
                                    checkedTrackColor = PhosphorPrimary.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("audio_master_switch")
                            )
                        }

                        HorizontalDivider(color = PhosphorBorder.copy(alpha = 0.3f))

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Alert Volume", fontSize = 12.sp, color = TextMuted, fontFamily = JetBrainsMonoFontFamily)
                                Text("${(prefs.volumeLevel * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PhosphorPrimary, fontFamily = JetBrainsMonoFontFamily)
                            }
                            Slider(
                                value = prefs.volumeLevel,
                                onValueChange = { onUpdatePrefs(prefs.copy(volumeLevel = it)) },
                                valueRange = 0.0f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = PhosphorPrimary,
                                    activeTrackColor = PhosphorPrimary,
                                    inactiveTrackColor = PhosphorSurfaceElevated
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("audio_volume_slider")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Haptic Vibration", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                                Text("Contextual waveforms for taps, warnings, and alarms", fontSize = 11.sp, color = TextMuted)
                            }
                            Switch(
                                checked = prefs.vibrationEnabled,
                                onCheckedChange = { onUpdatePrefs(prefs.copy(vibrationEnabled = it)) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PhosphorPrimary,
                                    checkedTrackColor = PhosphorPrimary.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("audio_vibration_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Voice Synthesizer (TTS)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                                Text("Spoken tactical announcements for critical alerts", fontSize = 11.sp, color = TextMuted)
                            }
                            Switch(
                                checked = prefs.voiceAlertsEnabled,
                                onCheckedChange = { onUpdatePrefs(prefs.copy(voiceAlertsEnabled = it)) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PhosphorPrimary,
                                    checkedTrackColor = PhosphorPrimary.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("audio_voice_switch")
                            )
                        }
                    }
                }
            }

            // 2. Alert Channels & Categories Card
            item {
                TacticalCard(title = "CATEGORY SOUND TOGGLES", icon = Icons.Default.Tune) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AudioToggleRow(
                            title = "UI Interaction Sounds",
                            subtitle = "Buttons, menu drawers, and navigation transitions",
                            icon = Icons.Default.TouchApp,
                            checked = prefs.uiSoundsEnabled,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(uiSoundsEnabled = it)) },
                            testTag = "audio_ui_switch"
                        )
                        AudioToggleRow(
                            title = "Security Detection Alerts",
                            subtitle = "Malware, spyware, and suspicious indicator alerts",
                            icon = Icons.Default.Security,
                            checked = prefs.detectionSoundsEnabled,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(detectionSoundsEnabled = it)) },
                            testTag = "audio_detection_switch"
                        )
                        AudioToggleRow(
                            title = "Cellular Radio Alerts",
                            subtitle = "Tower anomalies, TAC mutation, and IMSI catcher warnings",
                            icon = Icons.Default.CellTower,
                            checked = prefs.cellularAlertsEnabled,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(cellularAlertsEnabled = it)) },
                            testTag = "audio_cellular_switch"
                        )
                        AudioToggleRow(
                            title = "Network & DNS Threat Alerts",
                            subtitle = "Firewall egress blocks and malicious DNS interception",
                            icon = Icons.Default.WifiTethering,
                            checked = prefs.networkAlertsEnabled,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(networkAlertsEnabled = it)) },
                            testTag = "audio_network_switch"
                        )
                        AudioToggleRow(
                            title = "Bluetooth & BLE Alerts",
                            subtitle = "Nearby tracker beacon and BLE device notifications",
                            icon = Icons.Default.BluetoothSearching,
                            checked = prefs.bluetoothAlertsEnabled,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(bluetoothAlertsEnabled = it)) },
                            testTag = "audio_ble_switch"
                        )
                        AudioToggleRow(
                            title = "Privacy & Forensics Alerts",
                            subtitle = "Integrity checks, evidence logs, and report exports",
                            icon = Icons.Default.Shield,
                            checked = prefs.privacyAlertsEnabled,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(privacyAlertsEnabled = it)) },
                            testTag = "audio_privacy_switch"
                        )

                        HorizontalDivider(color = PhosphorBorder.copy(alpha = 0.3f))

                        AudioToggleRow(
                            title = "Critical Alarm Override",
                            subtitle = "Play critical alarms at full volume even if muted",
                            icon = Icons.Default.Warning,
                            checked = prefs.criticalAlarmOverride,
                            onCheckedChange = { onUpdatePrefs(prefs.copy(criticalAlarmOverride = it)) },
                            testTag = "audio_critical_override_switch"
                        )
                    }
                }
            }

            // 3. Interactive Sound Library Preview Card
            item {
                TacticalCard(title = "TEST SOUND LIBRARY (LIVE PREVIEW)", icon = Icons.Default.GraphicEq) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Tap any sound profile to audition the synthesized audio signature and haptic response:",
                            fontSize = 11.sp,
                            color = TextMuted
                        )

                        SoundPreviewGrid(onTestSound = onTestSound)
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(PhosphorSurfaceElevated)
                    .border(1.dp, PhosphorBorder.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = PhosphorPrimary, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PhosphorTextPrimary)
                Text(subtitle, fontSize = 10.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PhosphorPrimary,
                checkedTrackColor = PhosphorPrimary.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        )
    }
}

@Composable
private fun SoundPreviewGrid(onTestSound: (SentinelSoundEffect) -> Unit) {
    val previewItems = listOf(
        SentinelSoundEffect.UI_CLICK to Icons.Default.TouchApp,
        SentinelSoundEffect.SCAN_COMPLETE to Icons.Default.Radar,
        SentinelSoundEffect.CELLULAR_ANOMALY to Icons.Default.CellTower,
        SentinelSoundEffect.IMSI_WARNING to Icons.Default.Warning,
        SentinelSoundEffect.DNS_THREAT to Icons.Default.Dns,
        SentinelSoundEffect.TRACKER_WARNING to Icons.Default.BluetoothSearching,
        SentinelSoundEffect.INTEGRITY_VERIFIED to Icons.Default.VerifiedUser,
        SentinelSoundEffect.DETECTION_CRITICAL to Icons.Default.CrisisAlert
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        previewItems.chunked(2).forEach { rowPair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowPair.forEach { (effect, icon) ->
                    val isCrit = effect.isCritical
                    OutlinedButton(
                        onClick = { onTestSound(effect) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("preview_${effect.name.lowercase()}"),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isCrit) PhosphorRed.copy(alpha = 0.08f) else PhosphorSurfaceElevated,
                            contentColor = if (isCrit) PhosphorRed else PhosphorPrimary
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isCrit) PhosphorRed.copy(alpha = 0.5f) else PhosphorBorder
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                text = effect.title,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
