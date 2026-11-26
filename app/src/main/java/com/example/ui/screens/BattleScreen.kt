package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.game.audio.SoundEngine
import com.example.game.engine.GameEngine
import com.example.game.model.AiDifficulty
import com.example.game.render.BattlefieldRenderer
import com.example.game.sensor.TiltSensorController
import com.example.game.ui.CombatHud
import com.example.game.ui.ControlsOverlay
import com.example.game.ui.OffScreenThreatIndicators

@Composable
fun BattleScreen(
    difficulty: AiDifficulty,
    tiltEnabled: Boolean,
    audioEnabled: Boolean,
    onToggleTilt: () -> Unit,
    onToggleAudio: () -> Unit,
    onReportScore: (Int) -> Unit,
    onExitToMenu: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val soundEngine = remember(context) { SoundEngine(context.applicationContext) }
    val tiltController = remember(context) { TiltSensorController(context.applicationContext) }
    val engine = remember(soundEngine, difficulty) { GameEngine(soundEngine, difficulty) }
    val renderer = remember { BattlefieldRenderer() }

    LaunchedEffect(tiltEnabled) {
        tiltController.enabled = tiltEnabled
        if (tiltEnabled) tiltController.recalibrate()
    }
    LaunchedEffect(audioEnabled) {
        soundEngine.enabled = audioEnabled
    }

    var hudState by remember(engine) { mutableStateOf(engine.buildHudState(tiltEnabled, audioEnabled)) }
    var frameTick by remember { mutableLongStateOf(0L) }

    BackHandler {
        if (engine.isGameOver) {
            onReportScore(engine.score)
            onExitToMenu()
        } else {
            engine.isPaused = !engine.isPaused
            hudState = engine.buildHudState(tiltEnabled, audioEnabled)
        }
    }

    DisposableEffect(lifecycleOwner, tiltController, soundEngine) {
        tiltController.start()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    tiltController.recalibrate()
                    tiltController.start()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    tiltController.stop()
                    if (!engine.isGameOver) {
                        engine.isPaused = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            tiltController.stop()
            soundEngine.release()
            onReportScore(engine.score)
        }
    }

    LaunchedEffect(engine) {
        var lastFrameNanos = 0L
        var hudSyncAccum = 0f
        var reportedGameOver = false

        while (true) {
            withFrameNanos { nowNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = nowNanos
                }
                val dt = ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastFrameNanos = nowNanos

                engine.step(dt)
                frameTick = nowNanos

                if (engine.isGameOver && !reportedGameOver) {
                    reportedGameOver = true
                    onReportScore(engine.score)
                } else if (!engine.isGameOver) {
                    reportedGameOver = false
                }

                // Sync HUD state cleanly ~25Hz or immediately on reload/ammo/game-over changes
                hudSyncAccum += dt
                if (
                    hudSyncAccum >= 0.04f ||
                    engine.isGameOver != hudState.isGameOver ||
                    engine.player.ammoInMag != hudState.ammoInMag ||
                    engine.player.isReloadingMag != hudState.isReloadingMag
                ) {
                    hudSyncAccum = 0f
                    hudState = engine.buildHudState(tiltController.enabled, soundEngine.enabled)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Hardware-Accelerated 2.5D Tilted Perspective Battlefield Canvas with LOS Fog & Lighting
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick
            renderer.render(
                scope = this,
                engine = engine,
                tiltX = if (tiltController.enabled) tiltController.tiltX else 0f,
                tiltY = if (tiltController.enabled) tiltController.tiltY else 0f
            )
        }

        // 2. Edge Threat Chevrons pointing to nearby off-screen hostile tanks
        if (!hudState.isGameOver && !hudState.isPaused) {
            OffScreenThreatIndicators(
                playerX = engine.player.x,
                playerY = engine.player.y,
                enemies = engine.enemies
            )
        }

        // 3. Dual Analog Joysticks + Rapid-Fire Magazine Button + Circular-Arc Target Lock Button
        if (!hudState.isPaused && !hudState.isGameOver) {
            ControlsOverlay(
                ammoInMag = hudState.ammoInMag,
                magazineCapacity = hudState.magazineCapacity,
                isReloadingMag = hudState.isReloadingMag,
                magReloadProgress = hudState.magReloadProgress,
                hasTargetLock = hudState.hasTargetLock,
                overchargeActive = hudState.overchargeActive,
                onMoveInput = { x, y ->
                    engine.moveInputX = x
                    engine.moveInputY = y
                },
                onAimInput = { x, y ->
                    engine.aimInputX = x
                    engine.aimInputY = y
                },
                onFirePressedChange = { pressed ->
                    engine.firePressed = pressed
                },
                onFireTap = {
                    engine.requestFireOnce()
                    hudState = engine.buildHudState(tiltController.enabled, soundEngine.enabled)
                },
                onTargetLockTap = {
                    engine.activateTargetLock()
                    hudState = engine.buildHudState(tiltController.enabled, soundEngine.enabled)
                }
            )
        }

        // 4. Top HUD (Hull, 10/10 Ammo/Reload, Wave, Hostiles, Score, Timer, Pause) + Dialogs
        CombatHud(
            hudState = hudState,
            onPauseToggle = {
                engine.isPaused = !engine.isPaused
                hudState = engine.buildHudState(tiltEnabled, audioEnabled)
            },
            onToggleTilt = {
                onToggleTilt()
                hudState = engine.buildHudState(!tiltEnabled, audioEnabled)
            },
            onRecalibrateTilt = {
                tiltController.recalibrate()
            },
            onToggleAudio = {
                onToggleAudio()
                hudState = engine.buildHudState(tiltEnabled, !audioEnabled)
            },
            onRestart = {
                onReportScore(engine.score)
                engine.resetMatch(difficulty)
                tiltController.recalibrate()
                hudState = engine.buildHudState(tiltEnabled, audioEnabled)
            },
            onExitToMenu = {
                onReportScore(engine.score)
                onExitToMenu()
            }
        )
    }
}
