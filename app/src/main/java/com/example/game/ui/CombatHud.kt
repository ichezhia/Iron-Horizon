package com.example.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.HudUiState
import com.example.game.model.Tank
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun CombatHud(
    hudState: HudUiState,
    onPauseToggle: () -> Unit,
    onToggleTilt: () -> Unit,
    onRecalibrateTilt: () -> Unit,
    onToggleAudio: () -> Unit,
    onRestart: () -> Unit,
    onExitToMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Top HUD Strip
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .align(Alignment.TopCenter)
        ) {
            // Left: Hull Health Bar + 10-Round Magazine Status
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HealthStatusPanel(
                    hp = hudState.playerHp,
                    maxHp = hudState.playerMaxHp,
                    overchargeActive = hudState.overchargeActive
                )
                MagazineStatusPanel(
                    ammoInMag = hudState.ammoInMag,
                    magazineCapacity = hudState.magazineCapacity,
                    isReloadingMag = hudState.isReloadingMag,
                    magReloadProgress = hudState.magReloadProgress
                )
            }

            // Center: Wave / Hostiles / Score / Timer telemetry pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryPill(
                    label = stringResource(R.string.label_wave),
                    value = hudState.wave.toString().padStart(2, '0'),
                    accent = TacticalAmber
                )
                TelemetryPill(
                    label = stringResource(R.string.label_hostiles),
                    value = "${hudState.enemiesRemaining}/${hudState.totalWaveEnemies}",
                    accent = CrimsonAlert
                )
                TelemetryPill(
                    label = stringResource(R.string.label_score),
                    value = hudState.score.toString().padStart(5, '0'),
                    accent = SandText
                )
                TimerPill(elapsedSeconds = hudState.elapsedSeconds)
            }

            // Right: Pause Button (48dp touch target)
            Surface(
                shape = CircleShape,
                color = GunmetalSurface.copy(alpha = 0.84f),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, GunmetalBorder)
            ) {
                IconButton(
                    onClick = onPauseToggle,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("pause_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Pause,
                        contentDescription = stringResource(R.string.cd_pause_button),
                        tint = SandText
                    )
                }
            }
        }

        // Animated Wave Transition Banner
        AnimatedVisibility(
            visible = hudState.waveBannerText != null && !hudState.isPaused && !hudState.isGameOver,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 64.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(GunmetalDeep.copy(alpha = 0.88f))
                    .border(1.5.dp, TacticalAmber.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 22.dp, vertical = 7.dp)
            ) {
                Text(
                    text = hudState.waveBannerText.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = TacticalAmberBright
                )
            }
        }

        // Pause Overlay
        if (hudState.isPaused && !hudState.isGameOver) {
            PauseOverlayDialog(
                difficultyLabel = hudState.difficulty.label,
                tiltEnabled = hudState.tiltEnabled,
                audioEnabled = hudState.audioEnabled,
                onResume = onPauseToggle,
                onToggleTilt = onToggleTilt,
                onRecalibrateTilt = onRecalibrateTilt,
                onToggleAudio = onToggleAudio,
                onRestart = onRestart,
                onMainMenu = onExitToMenu
            )
        }

        // Game Over Debrief Overlay
        if (hudState.isGameOver) {
            GameOverDialog(
                hudState = hudState,
                onRestart = onRestart,
                onMainMenu = onExitToMenu
            )
        }
    }
}

/**
 * Draws compact directional threat chevrons along the screen perimeter pointing to nearby off-screen enemy tanks
 * (tuned for the tighter 2.25x tactical zoom viewport).
 */
@Composable
fun OffScreenThreatIndicators(
    playerX: Float,
    playerY: Float,
    enemies: List<Tank>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val marginX = size.width * 0.44f
        val marginY = size.height * 0.39f

        for (i in enemies.indices) {
            val e = enemies[i]
            if (!e.isAlive) continue
            val dx = e.x - playerX
            val dy = e.y - playerY
            // Inside tight zoomed viewport already -> skip off-screen chevron
            if (kotlin.math.abs(dx) < 185f && kotlin.math.abs(dy) < 105f) continue

            val distWorld = hypot(dx, dy)
            val proximityAlpha = (1f - (distWorld / 1450f)).coerceIn(0.32f, 0.88f)
            val angle = atan2(dy, dx)
            val cosA = cos(angle)
            val sinA = sin(angle)
            val scaleX = if (kotlin.math.abs(cosA) > 0.001f) marginX / kotlin.math.abs(cosA) else Float.MAX_VALUE
            val scaleY = if (kotlin.math.abs(sinA) > 0.001f) marginY / kotlin.math.abs(sinA) else Float.MAX_VALUE
            val dist = minOf(scaleX, scaleY)

            val tip = Offset(cx + cosA * dist, cy + sinA * dist)
            val left = Offset(
                tip.x - cos(angle - 0.52f) * 14f,
                tip.y - sin(angle - 0.52f) * 14f
            )
            val right = Offset(
                tip.x - cos(angle + 0.52f) * 14f,
                tip.y - sin(angle + 0.52f) * 14f
            )

            val path = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(left.x, left.y)
                lineTo(right.x, right.y)
                close()
            }
            drawPath(path, color = CrimsonAlert.copy(alpha = proximityAlpha))
        }
    }
}

@Composable
private fun HealthStatusPanel(
    hp: Int,
    maxHp: Int,
    overchargeActive: Boolean
) {
    val ratio = (hp.toFloat() / maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
    val barColor = when {
        ratio > 0.55f -> EmeraldIntegrity
        ratio > 0.28f -> TacticalAmber
        else -> CrimsonAlert
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = GunmetalSurface.copy(alpha = 0.85f),
        border = androidx.compose.foundation.BorderStroke(1.2.dp, GunmetalBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = barColor,
                modifier = Modifier.size(17.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.label_hull),
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteelText
                    )
                    Text(
                        text = "$hp/$maxHp",
                        style = MaterialTheme.typography.labelMedium,
                        color = SandText
                    )
                    if (overchargeActive) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = TacticalAmberBright,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(106.dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(GunmetalDeep)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(ratio)
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun MagazineStatusPanel(
    ammoInMag: Int,
    magazineCapacity: Int,
    isReloadingMag: Boolean,
    magReloadProgress: Float
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = GunmetalSurface.copy(alpha = 0.85f),
        border = androidx.compose.foundation.BorderStroke(
            1.2.dp,
            if (isReloadingMag) TacticalAmber else GunmetalBorder
        ),
        modifier = Modifier.testTag("hud_magazine_panel")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isReloadingMag) stringResource(R.string.label_reloading) else stringResource(R.string.label_ammo),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isReloadingMag) TacticalAmberBright else MutedSteelText
                )
                Text(
                    text = "$ammoInMag/$magazineCapacity",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (ammoInMag <= 2 && !isReloadingMag) CrimsonAlert else SandText
                )
            }

            if (isReloadingMag) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(GunmetalDeep)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(magReloadProgress.coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(4.dp))
                            .background(TacticalAmberBright)
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                    modifier = Modifier.width(96.dp)
                ) {
                    for (i in 0 until magazineCapacity) {
                        val filled = i < ammoInMag
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(7.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    when {
                                        !filled -> GunmetalDeep
                                        ammoInMag <= 2 -> CrimsonAlert
                                        else -> TacticalAmber
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryPill(
    label: String,
    value: String,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = GunmetalSurface.copy(alpha = 0.85f),
        border = androidx.compose.foundation.BorderStroke(1.dp, GunmetalBorder)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MutedSteelText
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun TimerPill(elapsedSeconds: Int) {
    val mins = elapsedSeconds / 60
    val secs = elapsedSeconds % 60
    val formatted = "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = GunmetalSurface.copy(alpha = 0.85f),
        border = androidx.compose.foundation.BorderStroke(1.dp, GunmetalBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Timer,
                contentDescription = null,
                tint = MutedSteelText,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = formatted,
                style = MaterialTheme.typography.labelMedium,
                color = SandText
            )
        }
    }
}

@Composable
private fun PauseOverlayDialog(
    difficultyLabel: String,
    tiltEnabled: Boolean,
    audioEnabled: Boolean,
    onResume: () -> Unit,
    onToggleTilt: () -> Unit,
    onRecalibrateTilt: () -> Unit,
    onToggleAudio: () -> Unit,
    onRestart: () -> Unit,
    onMainMenu: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB4080B0A))
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GunmetalSurface,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, TacticalAmber.copy(alpha = 0.65f)),
            modifier = Modifier
                .widthIn(min = 340.dp, max = 460.dp)
                .padding(16.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(20.dp)
            ) {
                Text(
                    text = stringResource(R.string.label_paused),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TacticalAmberBright
                )
                Text(
                    text = "AI DIFFICULTY: $difficultyLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteelText
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onToggleTilt,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("toggle_tilt_button")
                    ) {
                        Icon(Icons.Filled.ScreenRotation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (tiltEnabled) "TILT ON" else "TILT OFF",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    OutlinedButton(
                        onClick = onToggleAudio,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("toggle_audio_button")
                    ) {
                        Icon(
                            if (audioEnabled) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (audioEnabled) "SFX ON" else "SFX OFF",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                if (tiltEnabled) {
                    OutlinedButton(
                        onClick = onRecalibrateTilt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text("RECALIBRATE ZERO TILT ANGLE", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onResume,
                        colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = GunmetalDeep),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("resume_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_resume), style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onRestart,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("restart_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_restart), style = MaterialTheme.typography.labelLarge)
                    }
                }

                OutlinedButton(
                    onClick = onMainMenu,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("exit_menu_button")
                ) {
                    Icon(Icons.Outlined.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_main_menu), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun GameOverDialog(
    hudState: HudUiState,
    onRestart: () -> Unit,
    onMainMenu: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC2090B0A))
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GunmetalSurface,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, CrimsonAlert),
            modifier = Modifier
                .widthIn(min = 360.dp, max = 480.dp)
                .padding(16.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Warning,
                        contentDescription = null,
                        tint = CrimsonAlert,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = stringResource(R.string.label_game_over),
                        style = MaterialTheme.typography.headlineMedium,
                        color = CrimsonAlert
                    )
                }

                Text(
                    text = "DIFFICULTY: ${hudState.difficulty.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteelText
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatBox("SCORE", hudState.score.toString(), TacticalAmberBright, Modifier.weight(1f))
                    StatBox("WAVE", hudState.wave.toString().padStart(2, '0'), SandText, Modifier.weight(1f))
                    StatBox("KILLS", hudState.killsTotal.toString(), EmeraldIntegrity, Modifier.weight(1f))
                    StatBox("RICOCHET", hudState.ricochetKills.toString(), Color(0xFF66F0FF), Modifier.weight(1f))
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onRestart,
                        colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = GunmetalDeep),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("gameover_restart_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_restart), style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onMainMenu,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("gameover_menu_button")
                    ) {
                        Icon(Icons.Outlined.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_main_menu), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(GunmetalCard)
            .border(1.dp, GunmetalBorder, RoundedCornerShape(8.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MutedSteelText)
        Spacer(Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = color)
    }
}
