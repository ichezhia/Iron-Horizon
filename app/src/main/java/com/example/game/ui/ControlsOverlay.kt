package com.example.game.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.GunmetalDeep
import com.example.ui.theme.OliveLight
import com.example.ui.theme.SandText
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalAmberBright
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Dual-stick landscape combat controls:
 * - Bottom-Left: Semi-transparent analog joystick to drive & steer tank chassis
 * - Bottom-Right: Semi-transparent analog joystick to rotate independent upper turret 360°
 * - Above Right Joystick: Large circular Fire button with 10-round magazine segments & 2.0s reload ring
 * - Left of Fire Button (on the invisible circle centered on the Turret Joystick passing through Fire):
 *   Circular Auto-Aim / Target Lock button
 */
@Composable
fun ControlsOverlay(
    ammoInMag: Int,
    magazineCapacity: Int,
    isReloadingMag: Boolean,
    magReloadProgress: Float,
    hasTargetLock: Boolean,
    overchargeActive: Boolean,
    onMoveInput: (Float, Float) -> Unit,
    onAimInput: (Float, Float) -> Unit,
    onFirePressedChange: (Boolean) -> Unit,
    onFireTap: () -> Unit,
    onTargetLockTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Circular arc geometry centered on the turret joystick
    val joystickSize = 128.dp
    val fireSize = 74.dp
    val lockSize = 62.dp
    val orbitRadius = 112.dp
    // Target Lock placed at -136° on the exact same circle of radius 112dp centered at Turret Joystick
    // Fire sits at -90° (directly above turret joystick)
    val lockAngleRad = Math.toRadians(-136.0)
    val lockOffsetX = (orbitRadius.value * cos(lockAngleRad)).dp
    val lockOffsetY = (orbitRadius.value * sin(lockAngleRad)).dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Bottom-Left: Tank Chassis Drive Joystick
        VirtualAnalogJoystick(
            size = joystickSize,
            accentColor = OliveLight,
            label = "DRIVE",
            contentDesc = stringResource(R.string.cd_move_joystick),
            testTagName = "drive_joystick",
            onVectorChanged = onMoveInput,
            modifier = Modifier.align(Alignment.BottomStart)
        )

        // Bottom-Right Cluster: Turret Joystick + Fire & Target Lock on concentric circle
        Box(
            modifier = Modifier
                .size(width = 236.dp, height = 228.dp)
                .align(Alignment.BottomEnd)
        ) {
            // Subtle tactical orbital guide arc linking Target Lock and Fire around the Turret Joystick
            Canvas(modifier = Modifier.fillMaxSize()) {
                val joyCenter = Offset(
                    x = size.width - (joystickSize.toPx() * 0.5f),
                    y = size.height - (joystickSize.toPx() * 0.5f)
                )
                val rPx = orbitRadius.toPx()
                drawArc(
                    color = Color.White.copy(alpha = 0.08f),
                    startAngle = -150f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = Offset(joyCenter.x - rPx, joyCenter.y - rPx),
                    size = Size(rPx * 2f, rPx * 2f),
                    style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Turret Joystick anchored at bottom-right of cluster (circle center)
            VirtualAnalogJoystick(
                size = joystickSize,
                accentColor = TacticalAmber,
                label = "TURRET",
                contentDesc = stringResource(R.string.cd_turret_joystick),
                testTagName = "turret_joystick",
                onVectorChanged = onAimInput,
                modifier = Modifier.align(Alignment.BottomEnd)
            )

            // Fire Button directly above Turret Joystick center (-90°, radius = orbitRadius)
            val fireOffsetX = -(joystickSize - fireSize) * 0.5f
            val fireOffsetY = -orbitRadius - (joystickSize - fireSize) * 0.5f
            TacticalFireButton(
                size = fireSize,
                ammoInMag = ammoInMag,
                magazineCapacity = magazineCapacity,
                isReloadingMag = isReloadingMag,
                magReloadProgress = magReloadProgress,
                overchargeActive = overchargeActive,
                onPressedChange = onFirePressedChange,
                onTapFire = onFireTap,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = fireOffsetX, y = fireOffsetY)
            )

            // Target Lock / Auto-Aim Button directly to the left of Fire on the exact same circle
            val lockPosX = lockOffsetX - (joystickSize - lockSize) * 0.5f
            val lockPosY = lockOffsetY - (joystickSize - lockSize) * 0.5f
            TargetLockButton(
                size = lockSize,
                isLocked = hasTargetLock,
                onTap = onTargetLockTap,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = lockPosX, y = lockPosY)
            )
        }
    }
}

@Composable
private fun VirtualAnalogJoystick(
    size: Dp,
    accentColor: Color,
    label: String,
    contentDesc: String,
    testTagName: String,
    onVectorChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var isActive by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .testTag(testTagName)
            .semantics { contentDescription = contentDesc }
            .pointerInput(Unit) {
                val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
                val maxRadius = this.size.width * 0.36f

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    isActive = true

                    fun updateFromPosition(pos: Offset) {
                        val dx = pos.x - center.x
                        val dy = pos.y - center.y
                        val dist = hypot(dx, dy)
                        val clampedDist = dist.coerceAtMost(maxRadius)
                        val angle = atan2(dy, dx)
                        val ox = if (dist > 0.5f) cos(angle) * clampedDist else 0f
                        val oy = if (dist > 0.5f) sin(angle) * clampedDist else 0f
                        knobOffset = Offset(ox, oy)
                        onVectorChanged(ox / maxRadius, oy / maxRadius)
                    }

                    updateFromPosition(down.position)
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        updateFromPosition(change.position)
                        change.consume()
                    }

                    isActive = false
                    knobOffset = Offset.Zero
                    onVectorChanged(0f, 0f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            val outerR = this.size.minDimension * 0.46f
            val knobR = this.size.minDimension * 0.20f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GunmetalDeep.copy(alpha = if (isActive) 0.58f else 0.42f),
                        GunmetalDeep.copy(alpha = if (isActive) 0.34f else 0.22f)
                    ),
                    center = center,
                    radius = outerR
                ),
                radius = outerR,
                center = center
            )

            drawCircle(
                color = accentColor.copy(alpha = if (isActive) 0.72f else 0.36f),
                radius = outerR,
                center = center,
                style = Stroke(width = if (isActive) 2.6.dp.toPx() else 1.8.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = outerR * 0.55f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            val tickAngles = floatArrayOf(0f, 90f, 180f, 270f)
            for (deg in tickAngles) {
                val rad = Math.toRadians(deg.toDouble()).toFloat()
                val p0 = Offset(center.x + cos(rad) * (outerR - 7.dp.toPx()), center.y + sin(rad) * (outerR - 7.dp.toPx()))
                val p1 = Offset(center.x + cos(rad) * (outerR - 1.dp.toPx()), center.y + sin(rad) * (outerR - 1.dp.toPx()))
                drawLine(accentColor.copy(alpha = 0.45f), p0, p1, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }

            val knobCenter = center + knobOffset
            if (isActive && hypot(knobOffset.x, knobOffset.y) > 4f) {
                drawLine(
                    color = accentColor.copy(alpha = 0.5f),
                    start = center,
                    end = knobCenter,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            drawCircle(
                color = Color.Black.copy(alpha = 0.38f),
                radius = knobR,
                center = knobCenter + Offset(2f, 3f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isActive) 0.90f else 0.65f),
                        accentColor.copy(alpha = if (isActive) 0.55f else 0.36f)
                    ),
                    center = knobCenter - Offset(knobR * 0.25f, knobR * 0.25f),
                    radius = knobR * 1.2f
                ),
                radius = knobR,
                center = knobCenter
            )
            drawCircle(
                color = SandText.copy(alpha = if (isActive) 0.85f else 0.45f),
                radius = knobR,
                center = knobCenter,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        if (!isActive) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = SandText.copy(alpha = 0.52f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 11.dp)
            )
        }
    }
}

@Composable
private fun TacticalFireButton(
    size: Dp,
    ammoInMag: Int,
    magazineCapacity: Int,
    isReloadingMag: Boolean,
    magReloadProgress: Float,
    overchargeActive: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onTapFire: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(stiffness = 750f, dampingRatio = 0.6f),
        label = "fireButtonScale"
    )
    val ringColor = when {
        isReloadingMag -> TacticalAmber
        overchargeActive -> TacticalAmberBright
        else -> CrimsonAlert
    }
    val fireDesc = stringResource(R.string.cd_fire_button)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .scale(scale)
            .testTag("fire_button")
            .semantics { contentDescription = fireDesc }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    pressed = true
                    onPressedChange(true)
                    onTapFire()
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                    }
                    pressed = false
                    onPressedChange(false)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            val outerR = this.size.minDimension * 0.46f
            val ringStroke = 5.dp.toPx()

            drawCircle(
                color = GunmetalDeep.copy(alpha = 0.72f),
                radius = outerR,
                center = center
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = if (!isReloadingMag) 0.72f else 0.25f),
                        ringColor.copy(alpha = if (!isReloadingMag) 0.35f else 0.10f)
                    ),
                    center = center,
                    radius = outerR * 0.78f
                ),
                radius = outerR * 0.76f,
                center = center
            )

            val arcInset = ringStroke * 0.5f + 2.dp.toPx()
            val arcSize = Size(this.size.width - arcInset * 2f, this.size.height - arcInset * 2f)

            if (isReloadingMag) {
                // Smooth 2.0-second magazine reload progress ring
                drawArc(
                    color = Color.White.copy(alpha = 0.14f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(arcInset, arcInset),
                    size = arcSize,
                    style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = TacticalAmberBright,
                    startAngle = -90f,
                    sweepAngle = magReloadProgress.coerceIn(0f, 1f) * 360f,
                    useCenter = false,
                    topLeft = Offset(arcInset, arcInset),
                    size = arcSize,
                    style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                )
            } else {
                // 10 segmented magazine round arcs around perimeter
                val segSweep = 360f / magazineCapacity.coerceAtLeast(1)
                val gap = 6f
                for (i in 0 until magazineCapacity) {
                    val filled = i < ammoInMag
                    drawArc(
                        color = if (filled) ringColor else Color.White.copy(alpha = 0.15f),
                        startAngle = -90f + i * segSweep + gap * 0.5f,
                        sweepAngle = (segSweep - gap).coerceAtLeast(4f),
                        useCenter = false,
                        topLeft = Offset(arcInset, arcInset),
                        size = arcSize,
                        style = Stroke(width = ringStroke, cap = StrokeCap.Butt)
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = if (isReloadingMag) Icons.Filled.Refresh else Icons.Filled.GpsFixed,
                contentDescription = null,
                tint = if (isReloadingMag) TacticalAmberBright else SandText,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isReloadingMag) "RLD" else "$ammoInMag/$magazineCapacity",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                color = if (isReloadingMag) TacticalAmberBright else SandText
            )
        }
    }
}

@Composable
private fun TargetLockButton(
    size: Dp,
    isLocked: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.6f),
        label = "lockButtonScale"
    )
    val accent = if (isLocked) Color(0xFFFF2A2A) else SandText
    val lockDesc = stringResource(R.string.cd_lock_button)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .scale(scale)
            .testTag("target_lock_button")
            .semantics { contentDescription = lockDesc }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    pressed = true
                    onTap()
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                    }
                    pressed = false
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            val outerR = this.size.minDimension * 0.46f

            drawCircle(
                color = GunmetalDeep.copy(alpha = 0.72f),
                radius = outerR,
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        (if (isLocked) Color(0xFFFF2A2A) else TacticalAmber).copy(alpha = if (isLocked) 0.55f else 0.22f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerR * 0.85f
                ),
                radius = outerR * 0.85f,
                center = center
            )
            drawCircle(
                color = if (isLocked) Color(0xFFFF2A2A) else SandText.copy(alpha = 0.48f),
                radius = outerR,
                center = center,
                style = Stroke(width = if (isLocked) 2.6.dp.toPx() else 1.8.dp.toPx())
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Filled.CenterFocusStrong,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.btn_lock),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp
                ),
                color = accent
            )
        }
    }
}
