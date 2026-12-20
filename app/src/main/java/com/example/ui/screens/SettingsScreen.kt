package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.GameSettings
import com.example.game.model.GameUiState
import com.example.game.model.GraphicsQuality
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonStroke
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XoxoOrange
import com.example.ui.theme.XoxoCyan
import com.example.ui.theme.XoxoEmerald

/**
 * 2-column 16:9 landscape Settings & Credits screen displaying accurate CC-BY 4.0 / CC0 1.0
 * attribution for every active asset and live MANIFEST.json payload summary.
 */
@Composable
fun SettingsScreen(
    uiState: GameUiState,
    onUpdateSettings: ((GameSettings) -> GameSettings) -> Unit,
    onSelectQuality: (GraphicsQuality) -> Unit,
    onResetProgress: () -> Unit,
    onBack: () -> Unit
) {
    val settings = uiState.settings
    val manifest = uiState.manifestSummary
    var showResetDialog by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(id = R.string.cd_back),
                        tint = Color.White
                    )
                }
                Text(
                    text = stringResource(id = R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left column: Audio + Graphics
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsCard(title = stringResource(id = R.string.settings_audio), icon = Icons.Rounded.VolumeUp) {
                        SwitchSettingRow(
                            label = stringResource(id = R.string.settings_sfx),
                            checked = settings.sfxEnabled,
                            onCheckedChange = { onUpdateSettings { s -> s.copy(sfxEnabled = it) } }
                        )
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(id = R.string.settings_engine), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                Text("${(settings.engineVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = XoxoCyan)
                            }
                            Slider(
                                value = settings.engineVolume,
                                onValueChange = { v -> onUpdateSettings { s -> s.copy(engineVolume = v) } },
                                colors = SliderDefaults.colors(thumbColor = XoxoCyan, activeTrackColor = XoxoCyan)
                            )
                        }
                    }

                    SettingsCard(title = stringResource(id = R.string.settings_graphics), icon = Icons.Rounded.Tune) {
                        Text(
                            text = stringResource(id = R.string.settings_quality),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GraphicsQuality.entries.forEach { q ->
                                val selected = settings.graphicsQuality == q
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, if (selected) XoxoOrange else CarbonStroke, RoundedCornerShape(10.dp))
                                        .clickable { onSelectQuality(q) }
                                        .testTag("quality_${q.name.lowercase()}"),
                                    color = if (selected) XoxoOrange.copy(alpha = 0.2f) else ObsidianBg
                                ) {
                                    Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = q.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) XoxoOrange else TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                        SwitchSettingRow(
                            label = stringResource(id = R.string.settings_shadows),
                            checked = settings.shadowsEnabled,
                            onCheckedChange = { onUpdateSettings { s -> s.copy(shadowsEnabled = it) } }
                        )
                        SwitchSettingRow(
                            label = stringResource(id = R.string.settings_fps),
                            checked = settings.showFps,
                            onCheckedChange = { onUpdateSettings { s -> s.copy(showFps = it) } }
                        )
                        SwitchSettingRow(
                            label = stringResource(id = R.string.settings_haptics),
                            checked = settings.hapticsEnabled,
                            onCheckedChange = { onUpdateSettings { s -> s.copy(hapticsEnabled = it) } }
                        )
                    }
                }

                // Right column: Verified Credits & Reset
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsCard(title = stringResource(id = R.string.settings_credits), icon = Icons.Rounded.Info) {
                        Text(
                            text = "XOXO Studio · Motor 3D: Google Filament 1.57.1 (Bloom + HDRI SH + PointLights en túneles y garaje 3D).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Superauto PBR (CarConcept): Khronos Group / Eric Chadwick (CC-BY 4.0; malla base CC0 por Unity Fan).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "Texturas PBR 1K e HDRI nocturno (asphalt_track, concrete_block_wall, brushed_concrete, metal_plate_02, factory_wall, dresden_station_night): Poly Haven (CC0 1.0).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "Audio motor/derrape/impacto: Kenney / Landeplage (CC0 1.0). Arquitectura 3D de autopista, túneles, puentes y garaje generada con dichas texturas reales.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "MANIFEST.json: ${manifest.totalGlbModels} GLB + ${manifest.totalAudioFiles} OGG · ${manifest.totalOriginalKb} KB → ${manifest.totalOptimizedKb} KB (${manifest.savingsPercent}% ahorrado).",
                            style = MaterialTheme.typography.labelSmall,
                            color = XoxoEmerald
                        )
                    }

                    OutlinedButton(
                        onClick = { showResetDialog = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reset_progress_button"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = XoxoOrange),
                        border = BorderStroke(1.dp, XoxoOrange.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(id = R.string.settings_reset))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = CarbonCard,
            title = { Text("¿Reiniciar progreso?", color = Color.White) },
            text = { Text("Se restablecerán tus monedas, autos comprados, mejoras y récords locales.", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    onResetProgress()
                }) {
                    Text("Reiniciar", color = XoxoOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        color = CarbonCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, CarbonStroke)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(imageVector = icon, contentDescription = null, tint = XoxoCyan)
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
            content()
        }
    }
}

@Composable
private fun SwitchSettingRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = XoxoCyan
            )
        )
    }
}
