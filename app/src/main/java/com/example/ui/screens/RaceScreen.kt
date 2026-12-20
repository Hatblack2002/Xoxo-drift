package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.SoundManager
import com.example.game.engine.ControlInput
import com.example.game.engine.Race3DView
import com.example.game.model.CarCatalog
import com.example.game.model.GameUiState
import com.example.game.model.RaceHudState
import com.example.game.model.RaceResult
import com.example.ui.components.MetalPedalGraphic
import com.example.ui.components.NitroBottleIcon
import com.example.ui.components.TrackMinimap
import com.example.ui.components.chamferShape
import com.example.ui.theme.CarbonCard
import com.example.ui.theme.CarbonStroke
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XoxoCoralRed
import com.example.ui.theme.XoxoCyan
import com.example.ui.theme.XoxoEmerald
import com.example.ui.theme.XoxoGold
import com.example.ui.theme.XoxoOrange
import com.example.ui.theme.XoxoOrangeBright
import java.util.Locale

@Composable
fun RaceScreen(
    uiState: GameUiState,
    raceSessionKey: Int,
    soundManager: SoundManager,
    onHudUpdate: (RaceHudState) -> Unit,
    onSetPaused: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onBackLobby: () -> Unit
) {
    val selectedCar = CarCatalog.byId(uiState.progress.selectedCarId)
    val upgrades = uiState.progress.upgradesFor(selectedCar.id)
    val hud = uiState.raceHud

    var steerLeft by remember { mutableStateOf(false) }
    var steerRight by remember { mutableStateOf(false) }
    var throttle by remember { mutableStateOf(false) }
    var brake by remember { mutableStateOf(false) }
    var boost by remember { mutableStateOf(false) }

    BackHandler {
        if (hud.finishedResult != null) onBackLobby()
        else onSetPaused(!hud.isPaused)
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        Race3DView(
            playerCar = selectedCar,
            playerUpgrades = upgrades,
            previousBestMs = uiState.progress.bestRaceTimeMs,
            settings = uiState.settings,
            controlInput = ControlInput(
                throttle = throttle,
                brake = brake,
                steerLeft = steerLeft,
                steerRight = steerRight,
                boost = boost
            ),
            isPaused = hud.isPaused,
            raceSessionKey = raceSessionKey,
            soundManager = soundManager,
            onHudUpdate = onHudUpdate,
            modifier = Modifier.fillMaxSize()
        )

        // TOP-LEFT: Reference POS./VUELTA frosted card + live TrackMinimap!
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = ObsidianBg.copy(alpha = 0.66f),
                shape = chamferShape(10f),
                border = BorderStroke(1.dp, Color(0x40FFFFFF))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        modifier = Modifier.width(90.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "POS.",
                            style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "${hud.position}/${hud.totalRacers}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                fontStyle = FontStyle.Italic
                            ),
                            color = XoxoOrangeBright
                        )
                    }
                    Row(
                        modifier = Modifier.width(90.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(id = R.string.label_lap),
                            style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold),
                            color = TextSecondary
                        )
                        Text(
                            text = "${hud.lap}/${hud.totalLaps}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Black,
                                fontStyle = FontStyle.Italic
                            ),
                            color = Color.White
                        )
                    }
                }
            }

            if (hud.finishedResult == null) {
                TrackMinimap(
                    playerX = hud.playerX,
                    playerZ = hud.playerZ,
                    playerYawRad = hud.playerYawRad,
                    rivalPositions = hud.rivalPositions,
                    modifier = Modifier.size(width = 108.dp, height = 82.dp)
                )
            }
        }

        // TOP-RIGHT: Dramatic slanted KM/H speedometer + Pause icon button matching reference!
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(end = 16.dp, top = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(horizontalAlignment = Alignment.End) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "KM/H",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic
                        ),
                        color = Color(0xFFD5DCE8),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    Text(
                        text = "${hud.speedKmh}",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Black,
                            fontStyle = FontStyle.Italic,
                            shadow = Shadow(Color(0xCC000000), Offset(2f, 4f), 8f)
                        ),
                        color = Color.White
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatRaceTime(hud.raceTimeMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                        color = TextSecondary
                    )
                    if (uiState.settings.showFps) {
                        Text(
                            text = "${hud.fps} FPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = XoxoEmerald
                        )
                    }
                }
            }

            IconButton(
                onClick = { onSetPaused(true) },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ObsidianBg.copy(alpha = 0.68f))
                    .border(1.dp, Color(0x40FFFFFF), CircleShape)
                    .testTag("pause_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Pause,
                    contentDescription = stringResource(id = R.string.btn_pause),
                    tint = Color.White
                )
            }
        }

        // CENTER ALERTS (Countdown / Wrong Way / Drift Combo)
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hud.countdownSec > 0 && hud.finishedResult == null) {
                Text(
                    text = hud.countdownSec.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 86.sp,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Black,
                        shadow = Shadow(Color(0xCC000000), Offset(4f, 6f), 16f)
                    ),
                    color = XoxoOrangeBright
                )
            }
            if (hud.wrongWay && hud.finishedResult == null) {
                Surface(color = XoxoCoralRed.copy(alpha = 0.92f), shape = chamferShape(10f)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("DIRECCIÓN INCORRECTA", style = MaterialTheme.typography.labelLarge.copy(fontStyle = FontStyle.Italic), color = Color.White)
                    }
                }
            }
            if (hud.driftCombo > 0 && hud.finishedResult == null) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.78f),
                    shape = chamferShape(12f),
                    border = BorderStroke(1.5.dp, XoxoOrangeBright)
                ) {
                    Text(
                        text = "DRIFT +${hud.driftCombo}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic),
                        color = XoxoOrangeBright,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // BOTTOM DRIVING CONTROLS: Circular arrow rings (left) + Nitro radial bottle & metal pedals (right)
        if (hud.finishedResult == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Circular translucent steering rings
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    HoldCircleControl(
                        description = stringResource(id = R.string.label_controls_steer_left),
                        isActive = steerLeft,
                        accent = XoxoOrangeBright,
                        sizeDp = 74,
                        testTag = "steer_left_button",
                        onPressedChange = { steerLeft = it }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = if (steerLeft) ObsidianBg else Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    HoldCircleControl(
                        description = stringResource(id = R.string.label_controls_steer_right),
                        isActive = steerRight,
                        accent = XoxoOrangeBright,
                        sizeDp = 74,
                        testTag = "steer_right_button",
                        onPressedChange = { steerRight = it }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = if (steerRight) ObsidianBg else Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                // Right cluster: Glowing radial cyan NITRO bottle + ribbed Brake & Gas pedals!
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Radial Nitro Bottle Button floating above-left of pedals
                    Box(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(66.dp)
                            .semantics { contentDescription = "Activar nitro" }
                            .testTag("nitro_button")
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    boost = true
                                    waitForUpOrCancellation()
                                    boost = false
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = if (boost || hud.isBoosting) XoxoCyan.copy(alpha = 0.42f) else ObsidianBg.copy(alpha = 0.56f)
                            )
                            drawCircle(
                                color = Color(0x44FFFFFF),
                                style = Stroke(width = 6f)
                            )
                            drawArc(
                                color = if (hud.isBoosting) XoxoOrangeBright else XoxoCyan,
                                startAngle = -90f,
                                sweepAngle = 360f * hud.nitroCharge.coerceIn(0f, 1f),
                                useCenter = false,
                                style = Stroke(width = 6.5f, cap = StrokeCap.Round)
                            )
                        }
                        NitroBottleIcon(
                            tint = if (hud.isBoosting) XoxoOrangeBright else XoxoCyan,
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        // Ribbed Brake Pedal (shorter)
                        Box(
                            modifier = Modifier
                                .size(width = 58.dp, height = 82.dp)
                                .semantics { contentDescription = "Freno" }
                                .testTag("brake_button")
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        brake = true
                                        waitForUpOrCancellation()
                                        brake = false
                                    }
                                }
                        ) {
                            MetalPedalGraphic(
                                isGas = false,
                                isPressed = brake,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        // Ribbed Gas Pedal (taller throttle pedal)
                        Box(
                            modifier = Modifier
                                .size(width = 64.dp, height = 104.dp)
                                .semantics { contentDescription = "Acelerador" }
                                .testTag("gas_button")
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        throttle = true
                                        waitForUpOrCancellation()
                                        throttle = false
                                    }
                                }
                        ) {
                            MetalPedalGraphic(
                                isGas = true,
                                isPressed = throttle,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        // Pause Overlay
        if (hud.isPaused) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xBB070A10)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = CarbonCard,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.5.dp, XoxoOrange.copy(alpha = 0.65f)),
                    modifier = Modifier.widthIn(min = 320.dp, max = 420.dp).padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.btn_pause),
                            style = MaterialTheme.typography.headlineMedium.copy(fontStyle = FontStyle.Italic),
                            color = Color.White
                        )
                        Button(
                            onClick = { onSetPaused(false) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = XoxoOrange, contentColor = ObsidianBg)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(id = R.string.btn_resume), fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onRetry,
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(id = R.string.btn_race_again), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onBackLobby,
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text(stringResource(id = R.string.btn_back_lobby), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        hud.finishedResult?.let { res ->
            RaceResultOverlay(result = res, onRetry = onRetry, onBackLobby = onBackLobby)
        }
    }
}

@Composable
private fun RaceResultOverlay(
    result: RaceResult,
    onRetry: () -> Unit,
    onBackLobby: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xCC070A10)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = CarbonCard,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.5.dp, XoxoOrangeBright.copy(alpha = 0.75f)),
            modifier = Modifier.widthIn(min = 420.dp, max = 580.dp).padding(16.dp)
        ) {
            Row(
                modifier = Modifier.padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(0.42f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = if (result.position == 1) XoxoGold else XoxoOrangeBright,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = stringResource(id = R.string.label_finish_title),
                        style = MaterialTheme.typography.headlineMedium.copy(fontStyle = FontStyle.Italic),
                        color = Color.White
                    )
                    Text(
                        text = "${result.position}º LUGAR · ${formatRaceTime(result.raceTimeMs)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontStyle = FontStyle.Italic),
                        color = if (result.position == 1) XoxoGold else XoxoCyan
                    )
                    if (result.isNewBest) {
                        Text("¡NUEVO RÉCORD!", style = MaterialTheme.typography.labelSmall, color = XoxoEmerald)
                    }
                }

                Column(
                    modifier = Modifier.weight(0.58f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RewardRow("Premio por posición", result.positionReward)
                    RewardRow("Puntos de drift (${result.driftScore})", result.driftReward)
                    RewardRow("Bono de meta", result.finishBonus)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, XoxoGold.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .background(XoxoGold.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TOTAL", style = MaterialTheme.typography.labelLarge, color = XoxoGold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = XoxoGold, modifier = Modifier.size(16.dp))
                            Text(
                                text = "+${result.totalCoinsEarned}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = XoxoGold
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("retry_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = XoxoOrange, contentColor = ObsidianBg)
                        ) {
                            Text(stringResource(id = R.string.btn_race_again), fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onBackLobby,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("back_lobby_button")
                        ) {
                            Text(stringResource(id = R.string.btn_back_lobby), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RewardRow(label: String, amount: Int) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(text = "+$amount", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
    }
}

@Composable
private fun HoldCircleControl(
    description: String,
    isActive: Boolean,
    accent: Color,
    sizeDp: Int,
    testTag: String,
    onPressedChange: (Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(sizeDp.coerceAtLeast(48).dp)
            .clip(CircleShape)
            .background(if (isActive) accent else ObsidianBg.copy(alpha = 0.42f))
            .border(2.2.dp, if (isActive) Color.White else Color(0xCCFFFFFF), CircleShape)
            .semantics { contentDescription = description }
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressedChange(true)
                    waitForUpOrCancellation()
                    onPressedChange(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

private fun formatRaceTime(ms: Long): String {
    val totalSec = ms / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    val tenths = (ms % 1000L) / 100L
    return String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
}
