package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.map.CombatCatalog
import com.example.game.model.AiDifficulty
import com.example.ui.AppUiState
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldIntegrity
import com.example.ui.theme.GunmetalBorder
import com.example.ui.theme.GunmetalCard
import com.example.ui.theme.GunmetalDeep
import com.example.ui.theme.GunmetalSurface
import com.example.ui.theme.MutedSteelText
import com.example.ui.theme.SandText
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalAmberBright
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MainMenuScreen(
    uiState: AppUiState,
    onPlayClick: () -> Unit,
    onMapSelectClick: () -> Unit,
    onSelectDifficulty: (AiDifficulty) -> Unit,
    onToggleTilt: () -> Unit,
    onToggleAudio: () -> Unit
) {
    val activeSector = CombatCatalog.sectors.firstOrNull { it.id == uiState.selectedSectorId }
        ?: CombatCatalog.sectors.first()

    val infiniteTransition = rememberInfiniteTransition(label = "radarSweep")
    val radarAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radarAngle"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = activeSector.previewRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Gritty dark atmospheric tactical scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xF50B0E0D),
                        0.50f to Color(0xDD0D1110),
                        0.80f to Color(0x990C100F),
                        1.0f to Color(0xE80A0D0C)
                    )
                )
        )

        // Live subtle tactical radar reticle sweep
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.68f, size.height * 0.50f)
            val maxR = size.minDimension * 0.36f
            drawCircle(TacticalAmber.copy(alpha = 0.11f), radius = maxR, center = center, style = Stroke(1.5f))
            drawCircle(TacticalAmber.copy(alpha = 0.07f), radius = maxR * 0.62f, center = center, style = Stroke(1.2f))
            val rad = Math.toRadians(radarAngle.toDouble()).toFloat()
            val end = Offset(center.x + cos(rad) * maxR, center.y + sin(rad) * maxR)
            drawLine(TacticalAmber.copy(alpha = 0.25f), center, end, strokeWidth = 2.5f)
        }

        // Foreground Landscape Layout
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 28.dp, vertical = 16.dp)
        ) {
            // Left Hero Command Column
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1.22f)
                    .fillMaxHeight()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(GunmetalCard.copy(alpha = 0.88f))
                        .border(1.dp, TacticalAmber.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(EmeraldIntegrity)
                    )
                    Text(
                        text = "SECTOR 01  //  ${stringResource(activeSector.nameRes).uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalAmberBright
                    )
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.displayLarge,
                    color = SandText
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(3.dp)
                            .background(TacticalAmber)
                    )
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.labelLarge,
                        color = MutedSteelText
                    )
                }

                Spacer(Modifier.height(18.dp))

                // 4-Tier AI Difficulty Selector (Easy, Medium, Hard, Expert — default Medium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.label_difficulty),
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteelText
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(0.92f)
                    ) {
                        AiDifficulty.entries.forEach { tier ->
                            val selected = uiState.difficulty == tier
                            val tierColor = when (tier) {
                                AiDifficulty.EASY -> EmeraldIntegrity
                                AiDifficulty.MEDIUM -> TacticalAmber
                                AiDifficulty.HARD -> Color(0xFFFF7A2F)
                                AiDifficulty.EXPERT -> CrimsonAlert
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (selected) tierColor.copy(alpha = 0.22f)
                                        else GunmetalCard.copy(alpha = 0.78f)
                                    )
                                    .border(
                                        width = if (selected) 1.8.dp else 1.dp,
                                        color = if (selected) tierColor else GunmetalBorder,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectDifficulty(tier) }
                                    .testTag("difficulty_${tier.name.lowercase()}")
                            ) {
                                Text(
                                    text = tier.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = if (selected) tierColor else MutedSteelText
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Primary Actions Row: DEPLOY + MAP SELECT
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onPlayClick,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TacticalAmber,
                            contentColor = GunmetalDeep
                        ),
                        modifier = Modifier
                            .height(52.dp)
                            .width(184.dp)
                            .testTag("play_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_play),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    OutlinedButton(
                        onClick = onMapSelectClick,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, SandText.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = GunmetalSurface.copy(alpha = 0.72f),
                            contentColor = SandText
                        ),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("map_select_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Map,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_map_select),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.hint_controls),
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteelText.copy(alpha = 0.85f)
                )
            }

            Spacer(Modifier.width(20.dp))

            // Right Tactical Dossier Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GunmetalSurface.copy(alpha = 0.88f),
                border = BorderStroke(1.2.dp, GunmetalBorder),
                modifier = Modifier.width(244.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EmojiEvents,
                                contentDescription = null,
                                tint = TacticalAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.label_best_score),
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSteelText
                            )
                        }
                        Text(
                            text = uiState.bestScore.toString().padStart(5, '0'),
                            style = MaterialTheme.typography.titleMedium,
                            color = TacticalAmberBright
                        )
                    }

                    // Difficulty Tactical Intel Briefing
                    val briefText = when (uiState.difficulty) {
                        AiDifficulty.EASY -> "Slow patrols, wide aim spread, delayed enemy reactions."
                        AiDifficulty.MEDIUM -> "Balanced patrols, occasional flanking, fair aim spread."
                        AiDifficulty.HARD -> "Coordinated flanking, rapid turret tracking, tight fire."
                        AiDifficulty.EXPERT -> "Aggressive pursuit, predictive lead aim, instant lock."
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GunmetalCard.copy(alpha = 0.85f))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "HOSTILE INTEL // ${uiState.difficulty.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalAmberBright
                        )
                        Text(
                            text = briefText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSteelText
                        )
                    }

                    OutlinedButton(
                        onClick = onToggleTilt,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.tiltEnabled) TacticalAmber.copy(alpha = 0.65f) else GunmetalBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("menu_tilt_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ScreenRotation,
                            contentDescription = null,
                            tint = if (uiState.tiltEnabled) TacticalAmber else MutedSteelText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(if (uiState.tiltEnabled) R.string.label_tilt_on else R.string.label_tilt_off),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (uiState.tiltEnabled) SandText else MutedSteelText
                        )
                    }

                    OutlinedButton(
                        onClick = onToggleAudio,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.audioEnabled) TacticalAmber.copy(alpha = 0.65f) else GunmetalBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("menu_audio_toggle")
                    ) {
                        Icon(
                            imageVector = if (uiState.audioEnabled) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                            contentDescription = null,
                            tint = if (uiState.audioEnabled) TacticalAmber else MutedSteelText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(if (uiState.audioEnabled) R.string.label_audio_on else R.string.label_audio_off),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (uiState.audioEnabled) SandText else MutedSteelText
                        )
                    }
                }
            }
        }
    }
}
