package com.example.game.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.game.model.EnemyArchetype
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleType
import com.example.game.model.Tank
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Projection transform for our 2.5D tilted perspective camera.
 * Points with height z > 0 extrude radially away from the dynamically shifted vanishing point,
 * creating genuine 3D depth as the player moves or tilts the device.
 */
data class CameraProjection(
    val camX: Float,
    val camY: Float,
    val centerX: Float,
    val centerY: Float,
    val zoom: Float,
    val vpShiftX: Float, // Driven by device tiltX
    val vpShiftY: Float, // Driven by device tiltY
    val perspectiveStrength: Float = 0.00142f
) {
    val vpWorldX: Float = camX + vpShiftX
    val vpWorldY: Float = camY + vpShiftY

    fun project(wx: Float, wy: Float, wz: Float = 0f): Offset {
        val dx = wx - camX
        val dy = wy - camY
        val baseX = centerX + dx * zoom
        val baseY = centerY + dy * zoom
        if (wz == 0f) return Offset(baseX, baseY)

        val relX = wx - vpWorldX
        val relY = wy - vpWorldY
        val factor = wz * perspectiveStrength * zoom
        return Offset(
            x = baseX + relX * factor,
            y = baseY + relY * factor
        )
    }

    fun scaleLen(worldLen: Float): Float = worldLen * zoom
}

/**
 * Draws a gritty, battle-scarred 2.5D extruded volumetric obstacle (scorched brick buildings,
 * pitted concrete barricades, dark rusty steel barriers with specular glints, military crates, trees).
 */
fun DrawScope.drawExtrudedObstacle(
    obs: Obstacle,
    proj: CameraProjection,
    worldTime: Float,
    tiltX: Float = 0f,
    tiltY: Float = 0f
) {
    if (obs.type == ObstacleType.TREE) {
        draw25DTree(obs, proj, worldTime)
        return
    }

    val x0 = obs.x
    val y0 = obs.y
    val x1 = obs.x + obs.width
    val y1 = obs.y + obs.height
    val z = obs.elevation

    val bTL = proj.project(x0, y0, 0f)
    val bTR = proj.project(x1, y0, 0f)
    val bBR = proj.project(x1, y1, 0f)
    val bBL = proj.project(x0, y1, 0f)

    val tTL = proj.project(x0, y0, z)
    val tTR = proj.project(x1, y0, z)
    val tBR = proj.project(x1, y1, z)
    val tBL = proj.project(x0, y1, z)

    val palette = obstaclePalette(obs.type, obs.roofStyle, obs.hitFlash)

    val showLeft = proj.vpWorldX < x0
    val showRight = proj.vpWorldX > x1
    val showTop = proj.vpWorldY < y0
    val showBottom = proj.vpWorldY > y1

    // Top/Left walls catch low-angle golden directional sunlight; Right/Bottom are in deep shadow
    if (showTop) {
        drawQuad(bTL, bTR, tTR, tTL, palette.wallLight, palette.outline)
        drawWallDetails(obs, bTL, bTR, tTR, tTL, isVertical = false, tiltX = tiltX)
    }
    if (showBottom) {
        drawQuad(bBL, bBR, tBR, tBL, palette.wallDark, palette.outline)
        drawWallDetails(obs, bBL, bBR, tBR, tBL, isVertical = false, tiltX = tiltX)
    }
    if (showLeft) {
        drawQuad(bTL, bBL, tBL, tTL, palette.wallLight, palette.outline)
        drawWallDetails(obs, bTL, bBL, tBL, tTL, isVertical = true, tiltX = tiltX)
    }
    if (showRight) {
        drawQuad(bTR, bBR, tBR, tTR, palette.wallDark, palette.outline)
        drawWallDetails(obs, bTR, bBR, tBR, tTR, isVertical = true, tiltX = tiltX)
    }

    // Roof surface
    drawQuad(tTL, tTR, tBR, tBL, palette.roof, palette.outline)
    drawRoofDetails(obs, tTL, tTR, tBR, tBL, proj, tiltX, tiltY)

    // Sunlit rim highlight on top-left exposed architectural edge
    drawLine(
        color = Color(0x44FFD699),
        start = tTL,
        end = tTR,
        strokeWidth = proj.scaleLen(1.4f)
    )
    drawLine(
        color = Color(0x38FFD699),
        start = tTL,
        end = tBL,
        strokeWidth = proj.scaleLen(1.4f)
    )

    if (obs.destructible && obs.damageRatio > 0.08f) {
        drawDamageCracks(tTL, tTR, tBR, tBL, obs.damageRatio, obs.id)
    }
}

private fun DrawScope.drawWallDetails(
    obs: Obstacle,
    b0: Offset,
    b1: Offset,
    t1: Offset,
    t0: Offset,
    isVertical: Boolean,
    tiltX: Float
) {
    when (obs.type) {
        ObstacleType.BRICK_BUILDING -> {
            // Horizontal mortar courses & soot weathering band
            for (band in 1..3) {
                val frac = band * 0.25f
                drawLine(
                    Color(0x44100C0A),
                    lerpOffset(b0, t0, frac),
                    lerpOffset(b1, t1, frac),
                    strokeWidth = 1.6f
                )
            }
            // Blown-out dark recessed windows with faint dusk glass specular rim
            val winCount = if (isVertical) (obs.height / 38f).toInt().coerceIn(2, 4) else (obs.width / 40f).toInt().coerceIn(2, 4)
            for (i in 0 until winCount) {
                val u0 = (i + 0.24f) / winCount
                val u1 = (i + 0.72f) / winCount
                val wB0 = lerpOffset(lerpOffset(b0, b1, u0), lerpOffset(t0, t1, u0), 0.26f)
                val wB1 = lerpOffset(lerpOffset(b0, b1, u1), lerpOffset(t0, t1, u1), 0.26f)
                val wT1 = lerpOffset(lerpOffset(b0, b1, u1), lerpOffset(t0, t1, u1), 0.72f)
                val wT0 = lerpOffset(lerpOffset(b0, b1, u0), lerpOffset(t0, t1, u0), 0.72f)
                drawQuad(wB0, wB1, wT1, wT0, Color(0xE60C1013), Color(0x6640352D))
                drawLine(Color(0x3894B4C4), wT0, lerpOffset(wB1, wT1, 0.5f), strokeWidth = 1.4f)
            }
        }
        ObstacleType.BRICK_WALL -> {
            val mid0 = lerpOffset(b0, t0, 0.5f)
            val mid1 = lerpOffset(b1, t1, 0.5f)
            drawLine(Color(0x55120B09), mid0, mid1, strokeWidth = 2f)
        }
        ObstacleType.CONCRETE_BARRICADE -> {
            // Gritty worn amber-black tactical hazard strip
            val s0 = lerpOffset(b0, t0, 0.52f)
            val s1 = lerpOffset(b1, t1, 0.52f)
            drawLine(Color(0xBB9E7324), s0, s1, strokeWidth = 3.2f)
        }
        ObstacleType.STEEL_BARRIER -> {
            // Rusty armored steel plate with glossy tilt-reactive metallic specular streak
            val rust0 = lerpOffset(b0, t0, 0.22f)
            val rust1 = lerpOffset(b1, t1, 0.34f)
            drawLine(Color(0x8861351F), rust0, rust1, strokeWidth = 4f)

            val glintPos = (0.5f + tiltX * 0.28f).coerceIn(0.15f, 0.85f)
            val g0 = lerpOffset(b0, b1, glintPos)
            val g1 = lerpOffset(t0, t1, (glintPos + 0.14f).coerceAtMost(0.95f))
            drawLine(Color(0xAAD2F0FF), g0, g1, strokeWidth = 3.2f)
        }
        ObstacleType.WOODEN_CRATE -> {
            drawLine(Color(0x8824170B), b0, t1, strokeWidth = 2.2f)
        }
        else -> Unit
    }
}

private fun DrawScope.drawRoofDetails(
    obs: Obstacle,
    tl: Offset,
    tr: Offset,
    br: Offset,
    bl: Offset,
    proj: CameraProjection,
    tiltX: Float,
    tiltY: Float
) {
    when (obs.type) {
        ObstacleType.BRICK_BUILDING -> {
            // Weathered parapet concrete lip & recessed dark tar-gravel roof
            val inset = 0.10f
            val iTL = bilerp(tl, tr, br, bl, inset, inset)
            val iTR = bilerp(tl, tr, br, bl, 1f - inset, inset)
            val iBR = bilerp(tl, tr, br, bl, 1f - inset, 1f - inset)
            val iBL = bilerp(tl, tr, br, bl, inset, 1f - inset)
            drawQuad(iTL, iTR, iBR, iBL, Color(0xFF202224), Color(0xAA4A443E))

            // Battle soot & weathered roof ducts
            if (obs.roofStyle == 0) {
                val r0 = lerpOffset(iTL, iBL, 0.5f)
                val r1 = lerpOffset(iTR, iBR, 0.5f)
                drawLine(Color(0x885C4E44), r0, r1, strokeWidth = proj.scaleLen(3.2f))
                // Vent hatch
                val vTL = bilerp(tl, tr, br, bl, 0.62f, 0.22f)
                val vTR = bilerp(tl, tr, br, bl, 0.80f, 0.22f)
                val vBR = bilerp(tl, tr, br, bl, 0.80f, 0.42f)
                val vBL = bilerp(tl, tr, br, bl, 0.62f, 0.42f)
                drawQuad(vTL, vTR, vBR, vBL, Color(0xFF34393D), Color(0xFF141719))
            } else {
                // Rusted industrial HVAC unit + metallic skylight reflection
                val acTL = bilerp(tl, tr, br, bl, 0.20f, 0.24f)
                val acTR = bilerp(tl, tr, br, bl, 0.48f, 0.24f)
                val acBR = bilerp(tl, tr, br, bl, 0.48f, 0.54f)
                val acBL = bilerp(tl, tr, br, bl, 0.20f, 0.54f)
                drawQuad(acTL, acTR, acBR, acBL, Color(0xFF393E41), Color(0xFF191C1E))
                val fanC = bilerp(acTL, acTR, acBR, acBL, 0.5f, 0.5f)
                drawCircle(Color(0xFF15181A), radius = proj.scaleLen(7.5f), center = fanC)
                drawCircle(Color(0xFF535B60), radius = proj.scaleLen(7.5f), center = fanC, style = Stroke(1.4f))

                // Glossy skylight with subtle sky reflection
                val skTL = bilerp(tl, tr, br, bl, 0.58f, 0.56f)
                val skTR = bilerp(tl, tr, br, bl, 0.82f, 0.56f)
                val skBR = bilerp(tl, tr, br, bl, 0.82f, 0.78f)
                val skBL = bilerp(tl, tr, br, bl, 0.58f, 0.78f)
                drawQuad(skTL, skTR, skBR, skBL, Color(0xFF23323C), Color(0xFF4F5A61))
                drawLine(Color(0x66B4DCF0), skTL, lerpOffset(skTR, skBR, 0.4f), strokeWidth = 2f)
            }
        }
        ObstacleType.WOODEN_CRATE -> {
            // Military ammo crate with steel corner reinforcement & stencil dot
            drawLine(Color(0xFF2B1C0E), tl, br, strokeWidth = proj.scaleLen(2.2f))
            drawLine(Color(0xFF2B1C0E), tr, bl, strokeWidth = proj.scaleLen(2.2f))
            val c = bilerp(tl, tr, br, bl, 0.5f, 0.5f)
            drawCircle(Color(0xFF9C7834), radius = proj.scaleLen(2.8f), center = c)
        }
        ObstacleType.CONCRETE_BARRICADE -> {
            // Chipped concrete top with weathered caution dashes
            val mid0 = lerpOffset(tl, bl, 0.5f)
            val mid1 = lerpOffset(tr, br, 0.5f)
            drawLine(Color(0xFFA87B28), mid0, mid1, strokeWidth = proj.scaleLen(2.8f))
        }
        ObstacleType.STEEL_BARRIER -> {
            // Dark weathered steel with oxidized rust patches & bright tilt-reactive specular sheen
            val rustSpot = bilerp(tl, tr, br, bl, 0.28f, 0.35f)
            drawCircle(Color(0x665E3420), radius = proj.scaleLen(6f), center = rustSpot)

            val shift = (tiltX * 0.22f + tiltY * 0.14f).coerceIn(-0.25f, 0.25f)
            val s0 = bilerp(tl, tr, br, bl, (0.14f + shift).coerceIn(0.05f, 0.9f), 0.12f)
            val s1 = bilerp(tl, tr, br, bl, (0.86f + shift).coerceIn(0.1f, 0.95f), 0.88f)
            drawLine(Color(0xCCAEE8FF), s0, s1, strokeWidth = proj.scaleLen(2.2f))

            val rivets = listOf(
                bilerp(tl, tr, br, bl, 0.16f, 0.22f),
                bilerp(tl, tr, br, bl, 0.84f, 0.22f),
                bilerp(tl, tr, br, bl, 0.84f, 0.78f),
                bilerp(tl, tr, br, bl, 0.16f, 0.78f)
            )
            rivets.forEach { drawCircle(Color(0xFF9FB4C2), radius = proj.scaleLen(1.7f), center = it) }
        }
        ObstacleType.FOUNTAIN_MONUMENT -> {
            val wTL = bilerp(tl, tr, br, bl, 0.18f, 0.18f)
            val wTR = bilerp(tl, tr, br, bl, 0.82f, 0.18f)
            val wBR = bilerp(tl, tr, br, bl, 0.82f, 0.82f)
            val wBL = bilerp(tl, tr, br, bl, 0.18f, 0.82f)
            drawQuad(wTL, wTR, wBR, wBL, Color(0xFF192B30), Color(0xFF4E534F))
            // Glossy water specular streak inside stone basin
            drawLine(Color(0x558ACCE0), lerpOffset(wTL, wBL, 0.35f), lerpOffset(wTL, wTR, 0.65f), strokeWidth = 2.4f)
            val center = bilerp(tl, tr, br, bl, 0.5f, 0.5f)
            drawCircle(Color(0xFF565B57), radius = proj.scaleLen(9f), center = center)
            drawCircle(Color(0xFF2D4B54), radius = proj.scaleLen(4f), center = center)
        }
        else -> Unit
    }
}

private fun DrawScope.drawDamageCracks(
    tl: Offset,
    tr: Offset,
    br: Offset,
    bl: Offset,
    damageRatio: Float,
    seed: Int
) {
    val crackColor = Color(0xEE0B0807)
    val c = bilerp(tl, tr, br, bl, 0.5f, 0.5f)
    val p1 = bilerp(tl, tr, br, bl, if (seed % 2 == 0) 0.15f else 0.85f, 0.2f)
    drawLine(crackColor, p1, c, strokeWidth = 2.8f)
    if (damageRatio > 0.35f) {
        val p2 = bilerp(tl, tr, br, bl, 0.82f, 0.78f)
        drawLine(crackColor, c, p2, strokeWidth = 3.0f)
    }
    if (damageRatio > 0.65f) {
        val p3 = bilerp(tl, tr, br, bl, 0.22f, 0.84f)
        drawLine(crackColor, c, p3, strokeWidth = 3.4f)
        drawCircle(Color(0x99120D0B), radius = 8f, center = c)
    }
}

private fun DrawScope.draw25DTree(
    obs: Obstacle,
    proj: CameraProjection,
    worldTime: Float
) {
    val swayX = sin(worldTime * 1.8f + obs.id * 1.3f) * 3.0f
    val swayY = cos(worldTime * 1.4f + obs.id * 0.9f) * 2.2f

    val base = proj.project(obs.centerX, obs.centerY, 0f)
    val trunkTop = proj.project(obs.centerX + swayX * 0.2f, obs.centerY + swayY * 0.2f, 22f)
    drawLine(
        color = Color(0xFF2E2218),
        start = base,
        end = trunkTop,
        strokeWidth = proj.scaleLen(10f),
        cap = StrokeCap.Round
    )

    val tier1 = proj.project(obs.centerX + swayX * 0.45f, obs.centerY + swayY * 0.45f, 30f)
    val tier2 = proj.project(obs.centerX + swayX * 0.75f, obs.centerY + swayY * 0.75f, 52f)
    val tier3 = proj.project(obs.centerX + swayX, obs.centerY + swayY, 72f)

    // Gritty dark desaturated woodland pines with warm dusk sunlit rim highlights
    val c1 = if (obs.roofStyle == 0) Color(0xFF1A2A1D) else Color(0xFF1F2E1E)
    val c2 = if (obs.roofStyle == 0) Color(0xFF243827) else Color(0xFF2A3D26)
    val c3 = if (obs.roofStyle == 0) Color(0xFF334D34) else Color(0xFF3B5434)

    drawCircle(c1, radius = proj.scaleLen(26f), center = tier1)
    drawCircle(Color(0x66090F0A), radius = proj.scaleLen(26f), center = tier1, style = Stroke(width = 2.2f))
    drawCircle(c2, radius = proj.scaleLen(20f), center = tier2)
    drawCircle(c3, radius = proj.scaleLen(13f), center = tier3)
    // Subtle sunlit golden rim highlight on top-left crown
    drawCircle(
        color = Color(0x28FFD08A),
        radius = proj.scaleLen(7f),
        center = Offset(tier3.x - proj.scaleLen(3.5f), tier3.y - proj.scaleLen(3.5f))
    )
    if (obs.hitFlash > 0.1f) {
        drawCircle(Color(0x55FFE0B2), radius = proj.scaleLen(24f), center = tier2)
    }
}

/**
 * Draws a gritty, realistic modern military 2.5D tank with weathered treads, reactive armor (ERA) bricks,
 * metallic edge speculars, battle scratches, recessed engine vents, and elevated independent 360° turret.
 */
fun DrawScope.draw25DTank(
    tank: Tank,
    proj: CameraProjection,
    showAimSight: Boolean,
    dimmedInFog: Boolean = false
) {
    if (!tank.isAlive) return

    val baseCenter = proj.project(tank.x, tank.y, 0f)
    val hullCenter = proj.project(tank.x, tank.y, 13f)
    val turretCenter = proj.project(tank.x, tank.y, 24f)

    val hullDeg = (tank.hullAngle * 180.0 / PI).toFloat()
    val turretDeg = (tank.turretAngle * 180.0 / PI).toFloat()

    val palette = when {
        tank.isPlayer -> TankPalette(
            hull = Color(0xFF364232),
            hullLight = Color(0xFF53634D),
            turret = Color(0xFF3F4D3A),
            accent = if (tank.overchargeTimer > 0f) Color(0xFFFFD166) else Color(0xFFD98E2B)
        )
        tank.archetype == EnemyArchetype.SCOUT -> TankPalette(
            hull = Color(0xFF4D342D),
            hullLight = Color(0xFF6E4B42),
            turret = Color(0xFF593C34),
            accent = Color(0xFFD95338)
        )
        tank.archetype == EnemyArchetype.JUGGERNAUT -> TankPalette(
            hull = Color(0xFF282D33),
            hullLight = Color(0xFF444C57),
            turret = Color(0xFF31373F),
            accent = Color(0xFFCC2929)
        )
        tank.archetype == EnemyArchetype.STRIKER -> TankPalette(
            hull = Color(0xFF212A33),
            hullLight = Color(0xFF394857),
            turret = Color(0xFF2A3642),
            accent = Color(0xFF3EC6D6)
        )
        else -> TankPalette(
            hull = Color(0xFF3B2C2C),
            hullLight = Color(0xFF594242),
            turret = Color(0xFF473535),
            accent = Color(0xFFC93B3B)
        )
    }

    val alphaMult = if (dimmedInFog) 0.25f else 1f
    val r = proj.scaleLen(tank.radius)
    val hullLen = r * 2.10f
    val hullWid = r * 1.62f

    // 1. Soft-edged multi-layer directional sun shadow
    val shadowOffset = Offset(proj.scaleLen(12f), proj.scaleLen(10f))
    withTransform({
        translate(baseCenter.x + shadowOffset.x, baseCenter.y + shadowOffset.y)
        rotate(hullDeg, Offset.Zero)
    }) {
        drawRoundRect(
            color = Color(0x40020405).copy(alpha = 0.40f * alphaMult),
            topLeft = Offset(-hullLen * 0.56f, -hullWid * 0.58f),
            size = Size(hullLen * 1.12f, hullWid * 1.16f),
            cornerRadius = CornerRadius(r * 0.26f)
        )
        drawRoundRect(
            color = Color(0x88030506).copy(alpha = 0.65f * alphaMult),
            topLeft = Offset(-hullLen * 0.51f, -hullWid * 0.53f),
            size = Size(hullLen * 1.02f, hullWid * 1.06f),
            cornerRadius = CornerRadius(r * 0.22f)
        )
    }

    // 2. Heavy dark steel treads & lower armored chassis skirt
    withTransform({
        translate(baseCenter.x, baseCenter.y)
        rotate(hullDeg, Offset.Zero)
    }) {
        val treadH = hullWid * 0.25f
        drawRoundRect(
            color = Color(0xFF141716).copy(alpha = alphaMult),
            topLeft = Offset(-hullLen * 0.52f, -hullWid * 0.56f),
            size = Size(hullLen * 1.04f, treadH),
            cornerRadius = CornerRadius(r * 0.12f)
        )
        drawRoundRect(
            color = Color(0xFF141716).copy(alpha = alphaMult),
            topLeft = Offset(-hullLen * 0.52f, hullWid * 0.56f - treadH),
            size = Size(hullLen * 1.04f, treadH),
            cornerRadius = CornerRadius(r * 0.12f)
        )
        // Metallic worn steel track grousers
        val lugSpacing = hullLen * 0.15f
        val phaseShift = ((tank.treadPhase % 1f) + 1f) % 1f * lugSpacing
        var lx = -hullLen * 0.46f + phaseShift
        while (lx < hullLen * 0.46f) {
            drawLine(
                Color(0xFF39403E).copy(alpha = alphaMult),
                Offset(lx, -hullWid * 0.54f),
                Offset(lx, -hullWid * 0.54f + treadH),
                strokeWidth = 2.4f
            )
            drawLine(
                Color(0xFF39403E).copy(alpha = alphaMult),
                Offset(lx, hullWid * 0.54f - treadH),
                Offset(lx, hullWid * 0.54f),
                strokeWidth = 2.4f
            )
            lx += lugSpacing
        }
        drawRoundRect(
            color = Color(0xFF1A1E1C).copy(alpha = alphaMult),
            topLeft = Offset(-hullLen * 0.46f, -hullWid * 0.40f),
            size = Size(hullLen * 0.92f, hullWid * 0.80f),
            cornerRadius = CornerRadius(r * 0.16f)
        )
    }

    // 3. Elevated upper armored deck with ERA reactive armor plates, metallic scratches & engine exhaust
    val finalHullColor = (if (tank.hitFlash > 0.15f) Color(0xFFFFC98A) else palette.hull).copy(alpha = alphaMult)
    withTransform({
        translate(hullCenter.x, hullCenter.y)
        rotate(hullDeg, Offset.Zero)
    }) {
        drawRoundRect(
            color = finalHullColor,
            topLeft = Offset(-hullLen * 0.45f, -hullWid * 0.39f),
            size = Size(hullLen * 0.90f, hullWid * 0.78f),
            cornerRadius = CornerRadius(r * 0.16f)
        )
        // Subtle metallic directional specular bevel along upper armor edge
        drawRoundRect(
            color = palette.hullLight.copy(alpha = 0.85f * alphaMult),
            topLeft = Offset(-hullLen * 0.39f, -hullWid * 0.31f),
            size = Size(hullLen * 0.78f, hullWid * 0.62f),
            cornerRadius = CornerRadius(r * 0.10f),
            style = Stroke(width = 2.0f)
        )
        // Reactive armor (ERA) side bricks
        for (slot in -1..1) {
            val bx = slot * hullLen * 0.22f - hullLen * 0.08f
            drawRect(
                color = palette.hullLight.copy(alpha = 0.6f * alphaMult),
                topLeft = Offset(bx, -hullWid * 0.41f),
                size = Size(hullLen * 0.16f, hullWid * 0.09f)
            )
            drawRect(
                color = palette.hullLight.copy(alpha = 0.6f * alphaMult),
                topLeft = Offset(bx, hullWid * 0.32f),
                size = Size(hullLen * 0.16f, hullWid * 0.09f)
            )
        }
        // Subtle metallic battle scratches on glacis
        drawLine(
            Color(0x66BFC9C5).copy(alpha = 0.4f * alphaMult),
            Offset(hullLen * 0.10f, -hullWid * 0.18f),
            Offset(hullLen * 0.28f, -hullWid * 0.09f),
            strokeWidth = 1.4f
        )
        // Recessed dark engine grille vents + subtle heat glow
        for (i in -1..1) {
            val vy = i * hullWid * 0.14f
            drawLine(
                Color(0xFF101312).copy(alpha = alphaMult),
                Offset(-hullLen * 0.39f, vy),
                Offset(-hullLen * 0.21f, vy),
                strokeWidth = 3.2f
            )
        }
        // Front armored tactical headlamps
        drawCircle(palette.accent.copy(alpha = alphaMult), radius = r * 0.08f, center = Offset(hullLen * 0.40f, -hullWid * 0.22f))
        drawCircle(palette.accent.copy(alpha = alphaMult), radius = r * 0.08f, center = Offset(hullLen * 0.40f, hullWid * 0.22f))
    }

    // 4. Crisp tactical laser rangefinder line for player
    if (showAimSight) {
        val sightStart = Offset(
            turretCenter.x + cos(tank.turretAngle) * (r * 1.50f),
            turretCenter.y + sin(tank.turretAngle) * (r * 1.50f)
        )
        val sightEnd = Offset(
            turretCenter.x + cos(tank.turretAngle) * (r * 4.8f),
            turretCenter.y + sin(tank.turretAngle) * (r * 4.8f)
        )
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(Color(0x99FF3B30), Color(0x18FF3B30)),
                start = sightStart,
                end = sightEnd
            ),
            start = sightStart,
            end = sightEnd,
            strokeWidth = 2.0f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color(0xCCFF453A),
            radius = 3.2f,
            center = sightEnd
        )
    }

    // 5. Elevated independent 360-degree upper turret + heavy steel rifled barrel
    val recoilPx = proj.scaleLen(tank.recoilOffset)
    withTransform({
        translate(turretCenter.x, turretCenter.y)
        rotate(turretDeg, Offset.Zero)
    }) {
        val barrelLen = r * 1.70f
        val barrelW = r * 0.25f
        // Barrel shadow
        drawRoundRect(
            color = Color(0x66000000).copy(alpha = 0.45f * alphaMult),
            topLeft = Offset(r * 0.1f - recoilPx, -barrelW * 0.45f + 5f),
            size = Size(barrelLen, barrelW),
            cornerRadius = CornerRadius(3f)
        )
        // Gunmetal barrel body
        drawRoundRect(
            color = Color(0xFF1D2220).copy(alpha = alphaMult),
            topLeft = Offset(r * 0.1f - recoilPx, -barrelW * 0.5f),
            size = Size(barrelLen, barrelW),
            cornerRadius = CornerRadius(3f)
        )
        // Bore evacuator mid-collar
        drawRoundRect(
            color = Color(0xFF333B38).copy(alpha = alphaMult),
            topLeft = Offset(r * 0.65f - recoilPx, -barrelW * 0.66f),
            size = Size(r * 0.36f, barrelW * 1.32f),
            cornerRadius = CornerRadius(3f)
        )
        // Metallic specular ridge along barrel
        drawLine(
            color = Color(0x999EB0AA).copy(alpha = alphaMult),
            start = Offset(r * 0.18f - recoilPx, -barrelW * 0.22f),
            end = Offset(r * 0.1f + barrelLen * 0.88f - recoilPx, -barrelW * 0.22f),
            strokeWidth = 2.0f
        )
        // Heavy slotted muzzle brake
        drawRoundRect(
            color = Color(0xFF282F2C).copy(alpha = alphaMult),
            topLeft = Offset(r * 0.1f + barrelLen - r * 0.24f - recoilPx, -barrelW * 0.72f),
            size = Size(r * 0.28f, barrelW * 1.44f),
            cornerRadius = CornerRadius(2.5f)
        )
        drawRect(
            color = palette.accent.copy(alpha = alphaMult),
            topLeft = Offset(r * 0.1f + barrelLen - r * 0.28f - recoilPx, -barrelW * 0.52f),
            size = Size(r * 0.08f, barrelW * 1.04f)
        )

        // Beveled composite armor turret
        val tLen = r * 1.22f
        val tWid = r * 1.04f
        val tFill = (if (tank.hitFlash > 0.15f) Color(0xFFFFD6A5) else palette.turret).copy(alpha = alphaMult)
        drawRoundRect(
            color = Color(0xFF131715).copy(alpha = alphaMult),
            topLeft = Offset(-tLen * 0.54f, -tWid * 0.54f),
            size = Size(tLen * 1.08f, tWid * 1.08f),
            cornerRadius = CornerRadius(r * 0.26f)
        )
        drawRoundRect(
            color = tFill,
            topLeft = Offset(-tLen * 0.48f, -tWid * 0.48f),
            size = Size(tLen * 0.96f, tWid * 0.96f),
            cornerRadius = CornerRadius(r * 0.22f)
        )
        // Top metallic specular edge highlight
        drawLine(
            color = Color(0x55DCE8E2).copy(alpha = alphaMult),
            start = Offset(-tLen * 0.36f, -tWid * 0.42f),
            end = Offset(tLen * 0.34f, -tWid * 0.42f),
            strokeWidth = 2.0f
        )
        // Faction tactical identification stripe
        drawRect(
            color = palette.accent.copy(alpha = alphaMult),
            topLeft = Offset(-tLen * 0.44f, -tWid * 0.15f),
            size = Size(tLen * 0.16f, tWid * 0.30f)
        )
        // Commander cupola hatch + optical periscope
        drawCircle(
            color = palette.hullLight.copy(alpha = alphaMult),
            radius = r * 0.23f,
            center = Offset(-r * 0.12f, -r * 0.14f)
        )
        drawCircle(
            color = Color(0xFF131715).copy(alpha = alphaMult),
            radius = r * 0.23f,
            center = Offset(-r * 0.12f, -r * 0.14f),
            style = Stroke(width = 1.8f)
        )
        drawCircle(
            color = Color(0xFF5CE1E6).copy(alpha = 0.7f * alphaMult),
            radius = r * 0.06f,
            center = Offset(r * 0.22f, r * 0.16f)
        )
    }

    // 6. Compact tactical enemy armor bar when damaged and visible
    if (!tank.isPlayer && !dimmedInFog && tank.hp < tank.maxHp) {
        val barW = r * 2.0f
        val barH = 6.0f
        val bx = turretCenter.x - barW * 0.5f
        val by = turretCenter.y - r * 1.48f
        val ratio = (tank.hp.toFloat() / tank.maxHp).coerceIn(0f, 1f)
        drawRoundRect(
            color = Color(0xDD0A0D0C),
            topLeft = Offset(bx - 1.5f, by - 1.5f),
            size = Size(barW + 3f, barH + 3f),
            cornerRadius = CornerRadius(3f)
        )
        drawRoundRect(
            color = if (ratio > 0.45f) Color(0xFFE53935) else Color(0xFFFF8F00),
            topLeft = Offset(bx, by),
            size = Size(barW * ratio, barH),
            cornerRadius = CornerRadius(2f)
        )
    }
}

/**
 * Draws a sharp, animated tactical red target-lock reticle directly over the auto-aim locked enemy tank.
 */
fun DrawScope.drawTargetLockReticle(
    target: Tank,
    proj: CameraProjection,
    worldTime: Float
) {
    if (!target.isAlive) return
    val center = proj.project(target.x, target.y, 24f)
    val pulse = 1f + sin(worldTime * 11f) * 0.06f
    val boxR = proj.scaleLen(target.radius * 1.62f) * pulse
    val cornerLen = boxR * 0.42f
    val lockRed = Color(0xFFFF2A2A)
    val glowRed = Color(0x55FF2A2A)

    // Subtle outer targeting glow ring
    drawCircle(
        color = glowRed,
        radius = boxR * 1.08f,
        center = center,
        style = Stroke(width = 4.5f)
    )
    drawCircle(
        color = lockRed.copy(alpha = 0.72f),
        radius = boxR * 0.86f,
        center = center,
        style = Stroke(width = 1.6f)
    )

    // Rotating precision corner brackets
    val rotDeg = (worldTime * 36f) % 360f
    withTransform({
        translate(center.x, center.y)
        rotate(rotDeg, Offset.Zero)
    }) {
        val strokeW = 3.6f
        val signs = listOf(Pair(-1f, -1f), Pair(1f, -1f), Pair(1f, 1f), Pair(-1f, 1f))
        for ((sx, sy) in signs) {
            val corner = Offset(sx * boxR, sy * boxR)
            drawLine(lockRed, corner, Offset(corner.x - sx * cornerLen, corner.y), strokeWidth = strokeW, cap = StrokeCap.Square)
            drawLine(lockRed, corner, Offset(corner.x, corner.y - sy * cornerLen), strokeWidth = strokeW, cap = StrokeCap.Square)
        }
    }

    // Static crisp cardinal crosshair ticks + center diamond dot
    val tickInner = boxR * 0.30f
    val tickOuter = boxR * 0.62f
    drawLine(lockRed, Offset(center.x - tickOuter, center.y), Offset(center.x - tickInner, center.y), strokeWidth = 2.4f)
    drawLine(lockRed, Offset(center.x + tickInner, center.y), Offset(center.x + tickOuter, center.y), strokeWidth = 2.4f)
    drawLine(lockRed, Offset(center.x, center.y - tickOuter), Offset(center.x, center.y - tickInner), strokeWidth = 2.4f)
    drawLine(lockRed, Offset(center.x, center.y + tickInner), Offset(center.x, center.y + tickOuter), strokeWidth = 2.4f)
    drawCircle(lockRed, radius = 3.5f, center = center)
}

fun DrawScope.drawQuad(
    p0: Offset,
    p1: Offset,
    p2: Offset,
    p3: Offset,
    fill: Color,
    stroke: Color? = null
) {
    val path = Path().apply {
        moveTo(p0.x, p0.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        close()
    }
    drawPath(path, color = fill)
    if (stroke != null) {
        drawPath(path, color = stroke, style = Stroke(width = 1.6f))
    }
}

private fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

private fun bilerp(tl: Offset, tr: Offset, br: Offset, bl: Offset, u: Float, v: Float): Offset {
    val top = lerpOffset(tl, tr, u)
    val bot = lerpOffset(bl, br, u)
    return lerpOffset(top, bot, v)
}

private data class ObstaclePalette(
    val wallLight: Color,
    val wallDark: Color,
    val roof: Color,
    val outline: Color
)

private fun obstaclePalette(type: ObstacleType, style: Int, hitFlash: Float): ObstaclePalette {
    val base = when (type) {
        // Dark, scorched, desaturated modern urban masonry
        ObstacleType.BRICK_BUILDING -> when (style) {
            1 -> ObstaclePalette(Color(0xFF5C352A), Color(0xFF331B15), Color(0xFF363331), Color(0xFF17110F))
            2 -> ObstaclePalette(Color(0xFF523C32), Color(0xFF2D201B), Color(0xFF2E3135), Color(0xFF141212))
            else -> ObstaclePalette(Color(0xFF632D24), Color(0xFF361712), Color(0xFF3B2E29), Color(0xFF180E0C))
        }
        ObstacleType.BRICK_WALL -> ObstaclePalette(
            wallLight = Color(0xFF5C3128),
            wallDark = Color(0xFF361B16),
            roof = Color(0xFF4D4742),
            outline = Color(0xFF1A110E)
        )
        ObstacleType.CONCRETE_BARRICADE -> ObstaclePalette(
            wallLight = Color(0xFF5D6360),
            wallDark = Color(0xFF363A38),
            roof = Color(0xFF6E7572),
            outline = Color(0xFF1D201F)
        )
        ObstacleType.WOODEN_CRATE -> ObstaclePalette(
            wallLight = Color(0xFF63482B),
            wallDark = Color(0xFF3D2B19),
            roof = Color(0xFF755736),
            outline = Color(0xFF21160B)
        )
        ObstacleType.STEEL_BARRIER -> ObstaclePalette(
            wallLight = Color(0xFF43525C),
            wallDark = Color(0xFF242E36),
            roof = Color(0xFF546673),
            outline = Color(0xFF141A1F)
        )
        ObstacleType.FOUNTAIN_MONUMENT -> ObstaclePalette(
            wallLight = Color(0xFF5A5E5A),
            wallDark = Color(0xFF363936),
            roof = Color(0xFF696E69),
            outline = Color(0xFF1E211E)
        )
        ObstacleType.TREE -> ObstaclePalette(
            Color(0xFF243827), Color(0xFF17261A), Color(0xFF314A34), Color(0xFF0E1710)
        )
    }

    return if (hitFlash > 0.15f) {
        base.copy(
            wallLight = Color(0xFFD6B48A),
            roof = Color(0xFFE5C79E)
        )
    } else {
        base
    }
}

private data class TankPalette(
    val hull: Color,
    val hullLight: Color,
    val turret: Color,
    val accent: Color
)
