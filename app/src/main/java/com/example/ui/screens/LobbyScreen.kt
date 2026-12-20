package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.Garage3DView
import com.example.game.model.CarCatalog
import com.example.game.model.CarSpec
import com.example.game.model.CarUpgrades
import com.example.game.model.GameUiState
import com.example.game.model.UpgradeStat
import com.example.ui.components.CarSilhouetteThumbnail
import com.example.ui.components.SegmentedStatBar
import com.example.ui.components.XoxoStudioLogo
import com.example.ui.components.chamferShape
import com.example.ui.theme.CarbonStroke
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XoxoCyan
import com.example.ui.theme.XoxoEmerald
import com.example.ui.theme.XoxoGold
import com.example.ui.theme.XoxoOrange
import com.example.ui.theme.XoxoOrangeBright

private enum class GarageTab {
    GARAGE,
    UPGRADES,
    PAINT,
    SHOP
}

private data class PaintSwatch(val label: String, val uiColor: Color, val linearRgba: FloatArray)

private val PAINT_SWATCHES = listOf(
    PaintSwatch("Carmín", Color(0xFFD6192C), floatArrayOf(0.58f, 0.02f, 0.06f, 1f)),
    PaintSwatch("Zafiro", Color(0xFF0A4BFF), floatArrayOf(0.01f, 0.16f, 0.68f, 1f)),
    PaintSwatch("Naranja", Color(0xFFFF6A00), floatArrayOf(0.88f, 0.18f, 0.01f, 1f)),
    PaintSwatch("Solar", Color(0xFFFFB800), floatArrayOf(0.85f, 0.46f, 0.02f, 1f)),
    PaintSwatch("Esmeralda", Color(0xFF14A45B), floatArrayOf(0.01f, 0.42f, 0.22f, 1f)),
    PaintSwatch("Plata", Color(0xFFBCC7D8), floatArrayOf(0.58f, 0.62f, 0.68f, 1f)),
    PaintSwatch("Obsidiana", Color(0xFF202530), floatArrayOf(0.03f, 0.035f, 0.05f, 1f)),
    PaintSwatch("Violeta", Color(0xFF7B2CFF), floatArrayOf(0.24f, 0.04f, 0.72f, 1f))
)

/**
 * Full-screen 16:9 Garage Showroom matching the user's XOXO Drift reference image:
 * - Unobstructed real 3D garage bay (`garage_bay_3d.glb` with golden-orange glowing turntable ring).
 * - Left floating chamfered navigation rail: GARAGE, MEJORAS, PINTURA, TIENDA, AJUSTES.
 * - Top-right currency pill + Settings icon + segmented amber stats card.
 * - Bottom floating car carousel + bold chamfered blazing-orange CARRERA ▶ CTA.
 */
@Composable
fun LobbyScreen(
    uiState: GameUiState,
    onPrevCar: () -> Unit,
    onNextCar: () -> Unit,
    onSelectCarIndex: (Int) -> Unit,
    onBuyOrEquip: () -> Unit,
    onUpgrade: (UpgradeStat) -> Unit,
    onPlay: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val car = uiState.browsedCar
    val progress = uiState.progress
    val isOwned = car.id in progress.ownedCarIds
    val isEquipped = car.id == progress.selectedCarId
    val upgrades = progress.upgradesFor(car.id)
    val effectiveStats = car.effectiveStats(upgrades)

    var activeTab by remember { mutableStateOf(GarageTab.GARAGE) }
    var doorsOpen by remember { mutableStateOf(false) }
    var lightsOn by remember { mutableStateOf(true) }
    var customPaint by remember { mutableStateOf<FloatArray?>(null) }

    // Reset live paint preview when switching cars
    val displayedCars = remember(activeTab, progress.ownedCarIds) {
        if (activeTab == GarageTab.SHOP) CarCatalog.cars else CarCatalog.cars
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // FULL-SCREEN real 3D enclosed PBR garage bay with golden-orange turntable ring
        Garage3DView(
            carSpec = car,
            settings = uiState.settings,
            doorsOpen = doorsOpen,
            lightsOn = lightsOn,
            overridePaintRgba = customPaint,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle vignette so floating chrome stays legible without dulling the car
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x88080A10),
                        0.20f to Color.Transparent,
                        0.72f to Color.Transparent,
                        1.0f to Color(0xB8080A10)
                    )
                )
        )

        // TOP BAR: XOXO STUDIO logo (left) + Doors/Lights pills (center) + Coins & Settings (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            XoxoStudioLogo(markSize = 26.dp)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactShowroomToggle(
                    label = if (doorsOpen) "PUERTAS ON" else "PUERTAS",
                    active = doorsOpen,
                    accent = XoxoCyan,
                    icon = Icons.Rounded.MeetingRoom,
                    description = "Abrir o cerrar puertas y capó",
                    testTag = "toggle_doors_button",
                    onClick = { doorsOpen = !doorsOpen }
                )
                CompactShowroomToggle(
                    label = if (lightsOn) "LUCES ON" else "LUCES",
                    active = lightsOn,
                    accent = XoxoGold,
                    icon = Icons.Rounded.Lightbulb,
                    description = "Encender o apagar faros",
                    testTag = "toggle_lights_button",
                    onClick = { lightsOn = !lightsOn }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Real coins balance pill
                Surface(
                    shape = chamferShape(12f),
                    color = Color(0xCC11151F),
                    border = BorderStroke(1.dp, XoxoGold.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonetizationOn,
                            contentDescription = stringResource(id = R.string.cd_coin_icon),
                            tint = XoxoGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = formatCoins(progress.coins),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                fontStyle = FontStyle.Italic
                            ),
                            color = Color.White
                        )
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xCC11151F))
                        .border(1.dp, CarbonStroke, RoundedCornerShape(10.dp))
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(id = R.string.btn_settings),
                        tint = Color.White
                    )
                }
            }
        }

        // LEFT FLOATING MENU RAIL (GARAGE / MEJORAS / PINTURA / TIENDA / AJUSTES)
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 14.dp, top = 56.dp, bottom = 74.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GarageMenuButton("GARAGE", Icons.Rounded.DirectionsCar, activeTab == GarageTab.GARAGE) {
                activeTab = GarageTab.GARAGE
            }
            GarageMenuButton("MEJORAS", Icons.Rounded.Build, activeTab == GarageTab.UPGRADES) {
                activeTab = GarageTab.UPGRADES
            }
            GarageMenuButton("PINTURA", Icons.Rounded.Brush, activeTab == GarageTab.PAINT) {
                activeTab = GarageTab.PAINT
            }
            GarageMenuButton("TIENDA", Icons.Rounded.ShoppingCart, activeTab == GarageTab.SHOP) {
                activeTab = GarageTab.SHOP
                val firstLocked = CarCatalog.cars.indexOfFirst { it.id !in progress.ownedCarIds }
                if (firstLocked >= 0) {
                    customPaint = null
                    onSelectCarIndex(firstLocked)
                }
            }
            GarageMenuButton("AJUSTES", Icons.Rounded.Settings, false) {
                onOpenSettings()
            }
        }

        // RIGHT FLOATING TELEMETRY STATS + CONTEXTUAL PANEL (MEJORAS / PINTURA)
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 60.dp, end = 16.dp, bottom = 84.dp)
                .width(218.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Segmented Amber Stats Box (exact visual match!)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xBB0C1018),
                border = BorderStroke(1.dp, Color(0x44FFFFFF))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = car.name.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                fontStyle = FontStyle.Italic,
                                letterSpacing = 0.8.sp
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                        if (isEquipped) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(XoxoEmerald)
                            )
                        }
                    }
                    SegmentedStatBar("VELOCIDAD", effectiveStats.speed)
                    SegmentedStatBar("ACELERACIÓN", effectiveStats.accel)
                    SegmentedStatBar("MANEJO", effectiveStats.handling)
                    SegmentedStatBar("DRIFT", effectiveStats.drift)
                }
            }

            // Contextual inline drawer when MEJORAS is active
            if (activeTab == GarageTab.UPGRADES) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xD90E121B),
                    border = BorderStroke(1.dp, XoxoOrange.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (isOwned) "MEJORAS DISPONIBLES" else "COMPRA EL AUTO PARA MEJORAR",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            color = XoxoOrangeBright
                        )
                        if (isOwned) {
                            UpgradeMiniRow("VEL.", upgrades.speedLevel, progress.coins) { onUpgrade(UpgradeStat.SPEED) }
                            UpgradeMiniRow("ACEL.", upgrades.accelLevel, progress.coins) { onUpgrade(UpgradeStat.ACCEL) }
                            UpgradeMiniRow("MAN.", upgrades.handlingLevel, progress.coins) { onUpgrade(UpgradeStat.HANDLING) }
                            UpgradeMiniRow("DRIFT", upgrades.driftLevel, progress.coins) { onUpgrade(UpgradeStat.DRIFT) }
                        }
                    }
                }
            }

            // Contextual live PBR paint swatches when PINTURA is active
            if (activeTab == GarageTab.PAINT) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xD90E121B),
                    border = BorderStroke(1.dp, XoxoOrange.copy(alpha = 0.65f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "PINTURA EN VIVO 3D",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = XoxoOrangeBright
                            )
                            Text(
                                text = "Original",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = XoxoCyan,
                                modifier = Modifier.clickable { customPaint = null }
                            )
                        }
                        val rows = PAINT_SWATCHES.chunked(4)
                        rows.forEach { rowItems ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowItems.forEach { sw ->
                                    val selected = customPaint === sw.linearRgba
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(chamferShape(6f))
                                            .background(sw.uiColor)
                                            .border(
                                                if (selected) 2.dp else 1.dp,
                                                if (selected) Color.White else Color(0x55FFFFFF),
                                                chamferShape(6f)
                                            )
                                            .clickable { customPaint = sw.linearRgba }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // BOTTOM BAR: Floating Car Carousel Strip + bold chamfered CARRERA ▶ button!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        customPaint = null
                        onPrevCar()
                    },
                    modifier = Modifier.testTag("prev_car_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(id = R.string.cd_prev_car),
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    itemsIndexed(displayedCars) { idx, item ->
                        GarageCarCard(
                            car = item,
                            isSelected = idx == uiState.browsedCarIndex,
                            isOwned = item.id in progress.ownedCarIds,
                            isEquipped = item.id == progress.selectedCarId,
                            onClick = {
                                customPaint = null
                                onSelectCarIndex(idx)
                            }
                        )
                    }
                }

                IconButton(
                    onClick = {
                        customPaint = null
                        onNextCar()
                    },
                    modifier = Modifier.testTag("next_car_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(id = R.string.cd_next_car),
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // SIGNATURE CHAMPIONSHIP ORANGE CHAMFERED CTA BUTTON
            val ctaTestTag = when {
                !isOwned -> "buy_car_button"
                !isEquipped -> "equip_car_button"
                else -> "play_button"
            }
            val canAfford = progress.coins >= car.price
            val ctaBrush = when {
                !isOwned && !canAfford -> Brush.horizontalGradient(listOf(Color(0xFF2B313E), Color(0xFF1F242E)))
                !isOwned -> Brush.horizontalGradient(listOf(Color(0xFFD99400), XoxoGold))
                !isEquipped -> Brush.horizontalGradient(listOf(Color(0xFF0088B8), XoxoCyan))
                else -> Brush.horizontalGradient(listOf(XoxoOrange, XoxoOrangeBright))
            }
            Box(
                modifier = Modifier
                    .width(156.dp)
                    .height(62.dp)
                    .clip(chamferShape(18f))
                    .background(ctaBrush)
                    .border(1.5.dp, Color(0x99FFFFFF), chamferShape(18f))
                    .clickable {
                        if (isOwned && isEquipped) onPlay() else onBuyOrEquip()
                    }
                    .testTag(ctaTestTag),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    when {
                        !isOwned -> {
                            Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = if (canAfford) ObsidianBg else TextSecondary, modifier = Modifier.size(18.dp))
                            Text(
                                text = "${car.price}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    fontStyle = FontStyle.Italic
                                ),
                                color = if (canAfford) ObsidianBg else TextSecondary
                            )
                        }
                        !isEquipped -> Text(
                            text = "EQUIPAR",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Black,
                                fontStyle = FontStyle.Italic,
                                letterSpacing = 1.2.sp
                            ),
                            color = ObsidianBg
                        )
                        else -> {
                            Text(
                                text = "CARRERA",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Black,
                                    fontStyle = FontStyle.Italic,
                                    letterSpacing = 1.2.sp
                                ),
                                color = ObsidianBg
                            )
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GarageMenuButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgBrush = if (selected) {
        Brush.horizontalGradient(listOf(XoxoOrange, XoxoOrangeBright.copy(alpha = 0.85f)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xC811151E), Color(0x8811151E)))
    }
    Row(
        modifier = Modifier
            .width(126.dp)
            .heightIn(min = 48.dp)
            .clip(chamferShape(12f))
            .background(bgBrush)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Color(0xFFFFE09A) else Color(0x30FFFFFF),
                shape = chamferShape(12f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) Color.White else TextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                letterSpacing = 0.9.sp
            ),
            color = if (selected) Color.White else Color(0xFFE0E6F0),
            maxLines = 1
        )
    }
}

@Composable
private fun CompactShowroomToggle(
    label: String,
    active: Boolean,
    accent: Color,
    icon: ImageVector,
    description: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(chamferShape(10f))
            .border(1.dp, if (active) accent else Color(0x38FFFFFF), chamferShape(10f))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (active) accent.copy(alpha = 0.24f) else Color(0xBB10141E)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = description, tint = if (active) accent else Color.White, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = if (active) accent else Color.White)
        }
    }
}

@Composable
private fun GarageCarCard(
    car: CarSpec,
    isSelected: Boolean,
    isOwned: Boolean,
    isEquipped: Boolean,
    onClick: () -> Unit
) {
    val paintUiColor = Color(
        red = car.paintPrimaryRgba[0].coerceIn(0f, 1f).let { Math.pow(it.toDouble(), 0.45).toFloat() },
        green = car.paintPrimaryRgba[1].coerceIn(0f, 1f).let { Math.pow(it.toDouble(), 0.45).toFloat() },
        blue = car.paintPrimaryRgba[2].coerceIn(0f, 1f).let { Math.pow(it.toDouble(), 0.45).toFloat() },
        alpha = 1f
    )
    Box(
        modifier = Modifier
            .width(104.dp)
            .height(60.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) Color(0xDD1A1F2B) else Color(0xB80E121A))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) XoxoOrangeBright else Color(0x38FFFFFF),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .testTag("car_chip_${car.id}")
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        CarSilhouetteThumbnail(
            paintColor = paintUiColor,
            accentColor = Color(car.accentColorHex),
            modifier = Modifier.fillMaxSize().padding(bottom = 8.dp)
        )
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = car.name.removePrefix("XOXO "),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                color = if (isSelected) Color.White else TextSecondary,
                maxLines = 1
            )
            Icon(
                imageVector = when {
                    isEquipped -> Icons.Rounded.CheckCircle
                    isOwned -> Icons.Rounded.DirectionsCar
                    else -> Icons.Rounded.Lock
                },
                contentDescription = null,
                tint = when {
                    isEquipped -> XoxoEmerald
                    isOwned -> XoxoCyan
                    else -> XoxoGold
                },
                modifier = Modifier.size(11.dp)
            )
        }
    }
}

@Composable
private fun UpgradeMiniRow(
    label: String,
    level: Int,
    coins: Int,
    onUpgrade: () -> Unit
) {
    val isMaxed = level >= CarUpgrades.MAX_LEVEL
    val cost = CarUpgrades.upgradeCost(level)
    val canAfford = coins >= cost
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF171C28))
            .clickable(enabled = !isMaxed, onClick = onUpgrade)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label Nv.$level",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!isMaxed) {
                Icon(Icons.Rounded.Add, contentDescription = "Mejorar", tint = if (canAfford) XoxoGold else TextSecondary, modifier = Modifier.size(13.dp))
            }
            Text(
                text = if (isMaxed) "MAX" else "$cost",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = if (!isMaxed && canAfford) XoxoGold else TextSecondary
            )
        }
    }
}

private fun formatCoins(coins: Int): String =
    String.format(java.util.Locale.US, "%,d", coins)
