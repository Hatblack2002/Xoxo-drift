package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.XoxoStudioLogo
import com.example.ui.components.chamferShape
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.XoxoOrange
import com.example.ui.theme.XoxoOrangeBright
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val alpha = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        alpha.animateTo(1f, animationSpec = tween(480, easing = FastOutSlowInEasing))
        progress.animateTo(1f, animationSpec = tween(2200, easing = LinearEasing))
        delay(220)
        onFinished()
    }

    val pct = (progress.value * 100f).toInt().coerceIn(0, 100)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onFinished() }
            .testTag("splash_screen")
    ) {
        // Widescreen 16:9 key art
        Image(
            painter = painterResource(id = R.drawable.img_nfs_splash_wide),
            contentDescription = stringResource(id = R.string.studio_name),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Warm sunset amber & obsidian racing color grade matching visual reference
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xD8080A10),
                        0.46f to Color(0x5A1C0E05),
                        0.76f to Color(0x33FF6A00),
                        1.0f to Color(0x66080A10)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x88080A10),
                        0.32f to Color.Transparent,
                        0.68f to Color(0x44080A10),
                        1.0f to Color(0xEE080A10)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 28.dp, vertical = 18.dp)
                .alpha(alpha.value),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top-left XOXO STUDIO emblem
            XoxoStudioLogo(markSize = 30.dp)

            // Hero slanted XOXO Drift title stack matching reference
            Column(
                modifier = Modifier.padding(start = 6.dp),
                verticalArrangement = Arrangement.spacedBy((-8).dp)
            ) {
                Text(
                    text = "XOXO",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 54.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 3.sp,
                        shadow = Shadow(
                            color = Color(0xCC000000),
                            offset = Offset(4f, 6f),
                            blurRadius = 10f
                        )
                    ),
                    color = Color.White
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "DRIFT",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 46.sp,
                            fontWeight = FontWeight.Black,
                            fontStyle = FontStyle.Italic,
                            letterSpacing = 4.sp,
                            shadow = Shadow(
                                color = Color(0xCC3A1200),
                                offset = Offset(4f, 6f),
                                blurRadius = 12f
                            )
                        ),
                        color = XoxoOrangeBright
                    )
                    Surface(
                        shape = chamferShape(10f),
                        color = ObsidianBg.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, XoxoOrange.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "by XOXO STUDIO™",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Bottom center CTA banner + slanted orange progress bar matching reference
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(chamferShape(18f))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0x00FF7A00), Color(0xB80E1118), Color(0xB80E1118), Color(0x00FF7A00))
                            )
                        )
                        .border(1.dp, XoxoOrange.copy(alpha = 0.75f), chamferShape(18f))
                        .padding(horizontal = 28.dp, vertical = 7.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(text = "»", style = MaterialTheme.typography.titleMedium, color = XoxoOrangeBright)
                        Text(
                            text = "TOCA PARA COMENZAR",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                fontStyle = FontStyle.Italic,
                                letterSpacing = 2.sp
                            ),
                            color = Color.White
                        )
                        Text(text = "«", style = MaterialTheme.typography.titleMedium, color = XoxoOrangeBright)
                    }
                }

                // Slanted glowing CARGANDO... progress bar + %
                Row(
                    modifier = Modifier.fillMaxWidth(0.72f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "CARGANDO…",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp
                        ),
                        color = Color.White
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(chamferShape(6f))
                            .background(Color(0x66151922))
                            .border(1.dp, Color(0x55FFFFFF), chamferShape(6f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                                .height(7.dp)
                                .background(
                                    Brush.horizontalGradient(listOf(XoxoOrange, XoxoOrangeBright))
                                )
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Bold
                        ),
                        color = XoxoOrangeBright
                    )
                }

                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = "CARRERA  ·  VELOCIDAD  ·  ADRENALINA",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        letterSpacing = 2.6.sp
                    ),
                    color = TextSecondary
                )
            }
        }
    }
}
