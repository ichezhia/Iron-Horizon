package com.example.game.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import com.example.game.engine.GameEngine
import com.example.game.model.DecalKind
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleType
import com.example.game.model.Particle
import com.example.game.model.ParticleKind
import com.example.game.model.Pickup
import com.example.game.model.PickupType
import com.example.game.model.Shell
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Hardware-accelerated gritty 2.5D top-down battlefield renderer with:
 * - Tight 2.25x tactical camera zoom matching Touch Tanks 5 corner-to-corner combat
 * - Dynamic Line-of-Sight Fog-of-War shadow casting behind tall buildings & solid walls
 * - Weathered cracked asphalt, oil stains, and tilt-reactive glossy wet pavement puddles
 * - Simulated ray-traced lighting: high-contrast directional shadows, dynamic shell/explosion
 *   point lights, volumetric muzzle flashes, thick smoke plumes, and glowing ember sparks
 */
class BattlefieldRenderer {

    private val calloutPaint = android.graphics.Paint().apply {
        isAntiAlias = true
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        textSize = 34f
        setShadowLayer(8f, 0f, 2f, android.graphics.Color.BLACK)
    }

    // Deterministic wet puddles & oil slicks positioned across the urban crossroads
    private val puddles = listOf(
        PuddleSpec(430f, 575f, 44f, 22f, 0.25f),
        PuddleSpec(685f, 645f, 52f, 26f, -0.35f),
        PuddleSpec(895f, 485f, 38f, 20f, 0.50f),
        PuddleSpec(1025f, 685f, 48f, 24f, -0.18f),
        PuddleSpec(1290f, 560f, 56f, 25f, 0.30f),
        PuddleSpec(875f, 265f, 42f, 20f, -0.40f),
        PuddleSpec(915f, 920f, 46f, 22f, 0.22f),
        PuddleSpec(190f, 595f, 40f, 19f, 0.15f),
        PuddleSpec(1545f, 585f, 45f, 23f, -0.25f)
    )

    private val asphaltCracks = listOf(
        CrackSpec(290f, 555f, 355f, 580f, 385f, 565f),
        CrackSpec(615f, 605f, 655f, 635f, 695f, 622f),
        CrackSpec(860f, 360f, 892f, 402f, 875f, 440f),
        CrackSpec(930f, 755f, 905f, 795f, 940f, 830f),
        CrackSpec(1170f, 540f, 1225f, 565f, 1265f, 548f),
        CrackSpec(1430f, 635f, 1480f, 610f, 1525f, 628f),
        CrackSpec(470f, 165f, 525f, 182f, 565f, 168f),
        CrackSpec(1240f, 1020f, 1295f, 1005f, 1345f, 1026f)
    )

    fun render(
        scope: DrawScope,
        engine: GameEngine,
        tiltX: Float,
        tiltY: Float
    ) = with(scope) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@with

        // ~2.25x closer tactical zoom so player sees immediate surroundings and must scout corners!
        val zoom = (minOf(w / 390f, h / 220f)).coerceIn(1.75f, 3.0f)

        val halfViewW = (w * 0.5f) / zoom
        val halfViewH = (h * 0.5f) / zoom
        val clampedCamX = if (engine.map.width > halfViewW * 2f) {
            engine.cameraX.coerceIn(halfViewW - 24f, engine.map.width - halfViewW + 24f)
        } else {
            engine.map.width * 0.5f
        }
        val clampedCamY = if (engine.map.height > halfViewH * 2f) {
            engine.cameraY.coerceIn(halfViewH - 24f, engine.map.height - halfViewH + 24f)
        } else {
            engine.map.height * 0.5f
        }

        val vpShiftX = tiltX * 320f
        val vpShiftY = tiltY * 250f

        val proj = CameraProjection(
            camX = clampedCamX + engine.shakeOffsetX,
            camY = clampedCamY + engine.shakeOffsetY,
            centerX = w * 0.5f,
            centerY = h * 0.5f,
            zoom = zoom,
            vpShiftX = vpShiftX,
            vpShiftY = vpShiftY
        )

        // 1. Gritty weathered urban streets, asphalt cracks, oil stains & glossy wet puddles
        drawGrittyUrbanGround(engine, proj, tiltX, tiltY)

        // 2. Persistent tread marks & blast craters/rubble
        drawTreadMarks(engine, proj)
        drawGroundDecals(engine, proj)

        // 3. High-contrast soft-edged directional sunlight shadows
        drawDirectionalSunShadows(engine, proj)

        // 4. Tactical supply pickups
        drawPickups(engine.pickups, proj, engine.worldTime)

        // 5. Low/mid obstacles sorted farthest -> closest to vanishing point
        val intactObstacles = engine.obstacles.filter { !it.isDestroyed }
        val lowObstacles = intactObstacles.filter { it.elevation < 60f }
        val tallObstacles = intactObstacles.filter { it.elevation >= 60f }

        lowObstacles
            .sortedByDescending { distSqToVp(it, proj) }
            .forEach { obs -> drawExtrudedObstacle(obs, proj, engine.worldTime, tiltX, tiltY) }

        // 6. Enemy tanks (dimmed when occluded behind solid buildings/walls)
        val lockedTarget = engine.getLockedTarget()
        engine.enemies.forEach { enemy ->
            if (!enemy.isAlive) return@forEach
            val inLos = engine.hasDirectLosForPlayer(enemy.x, enemy.y)
            val recentlyFired = (engine.worldTime - enemy.lastFiredWorldTime) < 0.75f
            if (inLos || recentlyFired || enemy.id == lockedTarget?.id) {
                draw25DTank(enemy, proj, showAimSight = false, dimmedInFog = !inLos)
            }
        }

        // 7. Dynamic Line-of-Sight Fog-of-War Shadow Volumes behind tall buildings & solid walls!
        // Darkens & obscures unseen streets/alleys until the player drives around the corner.
        drawLineOfSightFogShadows(engine, proj)

        // 8. Player tank (always crisply illuminated above ground fog)
        draw25DTank(engine.player, proj, showAimSight = true, dimmedInFog = false)

        // 9. Tracer / plasma shells & glowing trails
        engine.shells.forEach { shell -> drawShell(shell, proj) }

        // 10. Tall 2.5D structures (scorched brick buildings & dark pine trees) above LOS floor shadow
        tallObstacles
            .sortedByDescending { distSqToVp(it, proj) }
            .forEach { obs -> drawExtrudedObstacle(obs, proj, engine.worldTime, tiltX, tiltY) }

        // 11. Simulated Ray-Traced Dynamic Point Lights (shells, muzzle flashes, fireballs)
        drawDynamicPointLights(engine, proj)

        // 12. Explosions, volumetric muzzle flashes, thick dark smoke plumes & lingering ember sparks
        drawParticles(engine.particles, proj)

        // 13. Sharp Tactical Red Target-Lock Reticle over locked enemy
        if (lockedTarget != null && lockedTarget.isAlive) {
            drawTargetLockReticle(lockedTarget, proj, engine.worldTime)
        }

        // 14. Floating combat callouts
        drawFloatingCallouts(engine, proj)

        // 15. High-contrast warm-dusk / gritty atmospheric lighting vignette
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x0AFFC278),
                    Color(0x1E080A0C),
                    Color(0x88040608)
                ),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = maxOf(w, h) * 0.68f
            )
        )
    }

    private fun distSqToVp(obs: Obstacle, proj: CameraProjection): Float {
        val dx = obs.centerX - proj.vpWorldX
        val dy = obs.centerY - proj.vpWorldY
        return dx * dx + dy * dy
    }

    private fun DrawScope.drawGrittyUrbanGround(
        engine: GameEngine,
        proj: CameraProjection,
        tiltX: Float,
        tiltY: Float
    ) {
        drawRect(color = Color(0xFF0E1112))

        val mapTL = proj.project(0f, 0f)
        val mapBR = proj.project(engine.map.width, engine.map.height)
        val arenaSize = Size(mapBR.x - mapTL.x, mapBR.y - mapTL.y)

        // Bombed urban earth / dark olive-charcoal soil
        drawRect(color = Color(0xFF202421), topLeft = mapTL, size = arenaSize)

        // Subtle concrete pavement grid seams
        val blockStep = 120f
        var gx = 0f
        while (gx <= engine.map.width) {
            drawLine(
                color = Color(0x1E000000),
                start = proj.project(gx, 0f),
                end = proj.project(gx, engine.map.height),
                strokeWidth = 1.6f
            )
            gx += blockStep
        }
        var gy = 0f
        while (gy <= engine.map.height) {
            drawLine(
                color = Color(0x1E000000),
                start = proj.project(0f, gy),
                end = proj.project(engine.map.width, gy),
                strokeWidth = 1.6f
            )
            gy += blockStep
        }

        // Weathered asphalt avenues + pitted concrete sidewalks
        for (road in engine.map.roads) {
            val sidewalkPad = 14f
            val swTL = proj.project(road.x - sidewalkPad, road.y - sidewalkPad)
            val swBR = proj.project(road.x + road.width + sidewalkPad, road.y + road.height + sidewalkPad)
            drawRect(
                color = Color(0xFF3A3D3B),
                topLeft = swTL,
                size = Size(swBR.x - swTL.x, swBR.y - swTL.y)
            )
            drawRect(
                color = Color(0xFF252826),
                topLeft = swTL,
                size = Size(swBR.x - swTL.x, swBR.y - swTL.y),
                style = Stroke(width = proj.scaleLen(2f))
            )

            val rTL = proj.project(road.x, road.y)
            val rBR = proj.project(road.x + road.width, road.y + road.height)
            // Dark tar-charcoal asphalt
            drawRect(
                color = Color(0xFF1B1E20),
                topLeft = rTL,
                size = Size(rBR.x - rTL.x, rBR.y - rTL.y)
            )

            // Faded weathered ochre center dashes
            val dashLen = 34f
            val gapLen = 28f
            if (road.horizontal) {
                val midY = road.y + road.height * 0.5f
                var rx = road.x + 24f
                while (rx < road.x + road.width - 24f) {
                    val endX = (rx + dashLen).coerceAtMost(road.x + road.width - 20f)
                    drawLine(
                        color = Color(0x55A88438),
                        start = proj.project(rx, midY),
                        end = proj.project(endX, midY),
                        strokeWidth = proj.scaleLen(2.8f)
                    )
                    rx += dashLen + gapLen
                }
            } else {
                val midX = road.x + road.width * 0.5f
                var ry = road.y + 24f
                while (ry < road.y + road.height - 24f) {
                    val endY = (ry + dashLen).coerceAtMost(road.y + road.height - 20f)
                    drawLine(
                        color = Color(0x55A88438),
                        start = proj.project(midX, ry),
                        end = proj.project(midX, endY),
                        strokeWidth = proj.scaleLen(2.8f)
                    )
                    ry += dashLen + gapLen
                }
            }
        }

        // Central dark wet cobblestone town plaza
        val pl = engine.map.plazaRect
        val pTL = proj.project(pl.x, pl.y)
        val pBR = proj.project(pl.x + pl.width, pl.y + pl.height)
        drawRect(
            color = Color(0xFF292B2A),
            topLeft = pTL,
            size = Size(pBR.x - pTL.x, pBR.y - pTL.y)
        )
        drawRect(
            color = Color(0xFF424542),
            topLeft = pTL,
            size = Size(pBR.x - pTL.x, pBR.y - pTL.y),
            style = Stroke(width = proj.scaleLen(4.5f))
        )
        val plazaCenter = proj.project(pl.x + pl.width * 0.5f, pl.y + pl.height * 0.5f)
        drawCircle(
            color = Color(0x30827D71),
            radius = proj.scaleLen(118f),
            center = plazaCenter,
            style = Stroke(width = proj.scaleLen(2.6f))
        )

        // Hairline weathered asphalt cracks
        for (c in asphaltCracks) {
            val a = proj.project(c.x0, c.y0)
            val b = proj.project(c.x1, c.y1)
            val d = proj.project(c.x2, c.y2)
            drawLine(Color(0xAA0A0C0D), a, b, strokeWidth = proj.scaleLen(1.6f))
            drawLine(Color(0x990A0C0D), b, d, strokeWidth = proj.scaleLen(1.3f))
        }

        // Glossy wet pavement puddles & oil stains with tilt-reactive specular sunlight sheen!
        for (p in puddles) {
            val center = proj.project(p.x, p.y)
            val rx = proj.scaleLen(p.rx)
            val ry = proj.scaleLen(p.ry)
            val sheenShiftX = tiltX * rx * 0.45f
            val sheenShiftY = tiltY * ry * 0.45f

            withTransform({
                translate(center.x, center.y)
                rotate((p.angle * 180.0 / PI).toFloat(), Offset.Zero)
            }) {
                // Dark wet oil/water puddle base
                drawOval(
                    color = Color(0xAA0D1318),
                    topLeft = Offset(-rx, -ry),
                    size = Size(rx * 2f, ry * 2f)
                )
                // Glossy simulated ray-traced reflection highlight reacting to device tilt
                drawOval(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0x00000000),
                            Color(0x4579A9C4),
                            Color(0x55FFD79A),
                            Color(0x00000000)
                        ),
                        start = Offset(-rx + sheenShiftX, -ry + sheenShiftY),
                        end = Offset(rx + sheenShiftX, ry + sheenShiftY)
                    ),
                    topLeft = Offset(-rx * 0.85f, -ry * 0.80f),
                    size = Size(rx * 1.70f, ry * 1.60f)
                )
            }
        }

        // Perimeter border trim
        drawRect(
            color = Color(0xFF171C1A),
            topLeft = mapTL,
            size = arenaSize,
            style = Stroke(width = proj.scaleLen(14f))
        )
    }

    /**
     * Casts dynamic Line-of-Sight shadow volumes behind all solid tall buildings and walls
     * from the player tank's eye position, darkening unseen areas around corners.
     */
    private fun DrawScope.drawLineOfSightFogShadows(engine: GameEngine, proj: CameraProjection) {
        val px = engine.player.x
        val py = engine.player.y
        val castDist = 1400f
        val fogColor = Color(0xDC050709)
        val penumbraColor = Color(0x55050709)

        for (i in engine.obstacles.indices) {
            val obs = engine.obstacles[i]
            if (!obs.blocksLineOfSight) continue

            // Skip very far off-screen occluders for crisp frame performance
            if (hypot(obs.centerX - px, obs.centerY - py) > 760f) continue

            val x0 = obs.x
            val y0 = obs.y
            val x1 = obs.x + obs.width
            val y1 = obs.y + obs.height

            // 4 corners in clockwise order
            val cornersX = floatArrayOf(x0, x1, x1, x0)
            val cornersY = floatArrayOf(y0, y0, y1, y1)

            // Cast shadow quad for every edge whose outward normal faces AWAY from the player
            // (or equivalently, every edge facing the player casts behind the box; casting back-facing edges
            // cleanly leaves the player-facing lit wall visible while darkening everything behind the structure!)
            val edgeNx = floatArrayOf(0f, 1f, 0f, -1f)
            val edgeNy = floatArrayOf(-1f, 0f, 1f, 0f)

            for (e in 0..3) {
                val next = (e + 1) and 3
                val ax = cornersX[e]
                val ay = cornersY[e]
                val bx = cornersX[next]
                val by = cornersY[next]

                val midX = (ax + bx) * 0.5f
                val midY = (ay + by) * 0.5f
                val toEdgeX = midX - px
                val toEdgeY = midY - py
                // If dot(toEdge, outwardNormal) > 0, this is a back-facing silhouette edge away from player
                if (toEdgeX * edgeNx[e] + toEdgeY * edgeNy[e] <= 0f) continue

                val daLen = hypot(ax - px, ay - py).coerceAtLeast(1f)
                val dbLen = hypot(bx - px, by - py).coerceAtLeast(1f)
                val farAx = ax + ((ax - px) / daLen) * castDist
                val farAy = ay + ((ay - py) / daLen) * castDist
                val farBx = bx + ((bx - px) / dbLen) * castDist
                val farBy = by + ((by - py) / dbLen) * castDist

                val pA = proj.project(ax, ay, 0f)
                val pB = proj.project(bx, by, 0f)
                val pFarB = proj.project(farBx, farBy, 0f)
                val pFarA = proj.project(farAx, farAy, 0f)

                val shadowPath = Path().apply {
                    moveTo(pA.x, pA.y)
                    lineTo(pB.x, pB.y)
                    lineTo(pFarB.x, pFarB.y)
                    lineTo(pFarA.x, pFarA.y)
                    close()
                }
                drawPath(shadowPath, color = fogColor)
                // Soft blurred penumbra rim along the sightline boundary
                drawLine(penumbraColor, pA, pFarA, strokeWidth = proj.scaleLen(9f))
                drawLine(penumbraColor, pB, pFarB, strokeWidth = proj.scaleLen(9f))
            }
        }
    }

    /**
     * Renders simulated ray-traced local point-light illumination from flying tracer shells,
     * muzzle blasts, and explosions onto the surrounding wet streets & walls.
     */
    private fun DrawScope.drawDynamicPointLights(engine: GameEngine, proj: CameraProjection) {
        // Transient point lights (muzzle blasts, explosions, ricochet sparks)
        for (i in engine.pointLights.indices) {
            val l = engine.pointLights[i]
            val fade = (1f - l.progress).coerceIn(0f, 1f)
            val alpha = l.peakAlpha * fade * fade
            val center = proj.project(l.x, l.y, 12f)
            val rad = proj.scaleLen(l.maxRadius * (0.72f + l.progress * 0.35f))
            val baseCol = Color(l.colorArgb.toInt())
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        baseCol.copy(alpha = alpha),
                        baseCol.copy(alpha = alpha * 0.35f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = rad
                ),
                radius = rad,
                center = center,
                blendMode = BlendMode.Screen
            )
        }

        // Active flying plasma/tracer shell dynamic point light pools
        for (i in engine.shells.indices) {
            val s = engine.shells[i]
            val center = proj.project(s.x, s.y, 16f)
            val rad = proj.scaleLen(58f)
            val glowColor = when {
                s.bouncedOnce -> Color(0xFF47E6FF)
                s.fromPlayer -> Color(0xFFFFA826)
                else -> Color(0xFFFF422E)
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = 0.42f),
                        glowColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = rad
                ),
                radius = rad,
                center = center,
                blendMode = BlendMode.Screen
            )
        }
    }

    private fun DrawScope.drawTreadMarks(engine: GameEngine, proj: CameraProjection) {
        val marks = engine.treadMarks
        for (i in marks.indices) {
            val tm = marks[i]
            val perpX = -sin(tm.angle) * tm.trackHalfSpan
            val perpY = cos(tm.angle) * tm.trackHalfSpan
            val c1 = proj.project(tm.x + perpX, tm.y + perpY)
            val c2 = proj.project(tm.x - perpX, tm.y - perpY)
            val seg = proj.scaleLen(5.5f)
            val dx = cos(tm.angle) * seg
            val dy = sin(tm.angle) * seg
            val color = Color(0xFF0A0C0B).copy(alpha = tm.alpha)
            drawLine(color, Offset(c1.x - dx, c1.y - dy), Offset(c1.x + dx, c1.y + dy), strokeWidth = proj.scaleLen(4.5f))
            drawLine(color, Offset(c2.x - dx, c2.y - dy), Offset(c2.x + dx, c2.y + dy), strokeWidth = proj.scaleLen(4.5f))
        }
    }

    private fun DrawScope.drawGroundDecals(engine: GameEngine, proj: CameraProjection) {
        for (i in engine.decals.indices) {
            val d = engine.decals[i]
            val center = proj.project(d.x, d.y)
            val r = proj.scaleLen(d.radius)
            when (d.kind) {
                DecalKind.SCORCH -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xEE070606).copy(alpha = d.alpha),
                                Color(0x88151210).copy(alpha = d.alpha),
                                Color.Transparent
                            ),
                            center = center,
                            radius = r
                        ),
                        radius = r,
                        center = center
                    )
                }
                DecalKind.RUBBLE_BRICK, DecalKind.RUBBLE_CONCRETE, DecalKind.RUBBLE_WOOD -> {
                    val col = when (d.kind) {
                        DecalKind.RUBBLE_WOOD -> Color(0xFF4A341D)
                        DecalKind.RUBBLE_CONCRETE -> Color(0xFF4C514F)
                        else -> Color(0xFF4F261D)
                    }
                    for (k in 0..6) {
                        val a = d.angle + k * 0.92f
                        val dist = r * (0.22f + (k % 3) * 0.22f)
                        val px = center.x + cos(a) * dist
                        val py = center.y + sin(a) * dist
                        drawRect(
                            color = col.copy(alpha = 0.88f),
                            topLeft = Offset(px - r * 0.13f, py - r * 0.09f),
                            size = Size(r * 0.26f, r * 0.18f)
                        )
                    }
                }
                DecalKind.TANK_WRECK -> {
                    withTransform({
                        translate(center.x, center.y)
                        rotate((d.angle * 180.0 / PI).toFloat(), Offset.Zero)
                    }) {
                        drawRect(
                            color = Color(0xEE121313),
                            topLeft = Offset(-r * 0.85f, -r * 0.58f),
                            size = Size(r * 1.7f, r * 1.16f)
                        )
                        drawCircle(
                            color = Color(0xDD22201E),
                            radius = r * 0.42f,
                            center = Offset(r * 0.08f, -r * 0.06f)
                        )
                        // Faint glowing smoldering engine ember inside wreck
                        drawCircle(
                            color = Color(0x88FF551A),
                            radius = r * 0.18f,
                            center = Offset(-r * 0.34f, 0f)
                        )
                    }
                }
            }
        }
    }

    private fun DrawScope.drawDirectionalSunShadows(engine: GameEngine, proj: CameraProjection) {
        // Dramatic low-angle dusk directional sunlight casting deep multi-layer soft shadows
        val sunDx = 0.68f
        val sunDy = 0.52f
        val umbraColor = Color(0x88030506)
        val penumbraColor = Color(0x38030506)

        for (i in engine.obstacles.indices) {
            val obs = engine.obstacles[i]
            if (obs.isDestroyed) continue
            val sx = obs.elevation * sunDx
            val sy = obs.elevation * sunDy
            if (obs.type == ObstacleType.TREE) {
                val c = proj.project(obs.centerX + sx * 0.58f, obs.centerY + sy * 0.58f)
                drawCircle(penumbraColor, radius = proj.scaleLen(33f), center = c)
                drawCircle(umbraColor, radius = proj.scaleLen(25f), center = c)
            } else {
                val bTR = proj.project(obs.x + obs.width, obs.y)
                val bBR = proj.project(obs.x + obs.width, obs.y + obs.height)
                val bBL = proj.project(obs.x, obs.y + obs.height)

                // Soft outer penumbra
                val pTR = proj.project(obs.x + obs.width + sx * 1.12f, obs.y + sy * 1.12f)
                val pBR = proj.project(obs.x + obs.width + sx * 1.12f, obs.y + obs.height + sy * 1.12f)
                val pBL = proj.project(obs.x + sx * 1.12f, obs.y + obs.height + sy * 1.12f)
                drawQuad(bTR, pTR, pBR, bBR, penumbraColor)
                drawQuad(bBL, bBR, pBR, pBL, penumbraColor)

                // Deep inner umbra
                val sTR = proj.project(obs.x + obs.width + sx, obs.y + sy)
                val sBR = proj.project(obs.x + obs.width + sx, obs.y + obs.height + sy)
                val sBL = proj.project(obs.x + sx, obs.y + obs.height + sy)
                drawQuad(bTR, sTR, sBR, bBR, umbraColor)
                drawQuad(bBL, bBR, sBR, sBL, umbraColor)
            }
        }
    }

    private fun DrawScope.drawPickups(pickups: List<Pickup>, proj: CameraProjection, worldTime: Float) {
        for (i in pickups.indices) {
            val p = pickups[i]
            val bobZ = 10f + sin(worldTime * 4.5f + p.id) * 4.2f
            val ground = proj.project(p.x, p.y, 0f)
            val pos = proj.project(p.x, p.y, bobZ)
            val r = proj.scaleLen(13f)
            val color = if (p.type == PickupType.REPAIR_KIT) Color(0xFF3FD684) else Color(0xFFFFC857)

            drawCircle(Color(0x66000000), radius = r * 0.85f, center = ground)
            drawCircle(color.copy(alpha = 0.24f), radius = r * 1.5f, center = pos)
            drawCircle(Color(0xFF141B18), radius = r, center = pos)
            drawCircle(color, radius = r, center = pos, style = Stroke(width = 2.6f))

            if (p.type == PickupType.REPAIR_KIT) {
                drawLine(color, Offset(pos.x - r * 0.45f, pos.y), Offset(pos.x + r * 0.45f, pos.y), strokeWidth = 3.5f, cap = StrokeCap.Round)
                drawLine(color, Offset(pos.x, pos.y - r * 0.45f), Offset(pos.x, pos.y + r * 0.45f), strokeWidth = 3.5f, cap = StrokeCap.Round)
            } else {
                drawCircle(color, radius = r * 0.4f, center = pos)
            }
        }
    }

    private fun DrawScope.drawShell(shell: Shell, proj: CameraProjection) {
        val coreColor = when {
            shell.bouncedOnce -> Color(0xFF70F4FF)
            shell.fromPlayer -> Color(0xFFFFD86B)
            else -> Color(0xFFFF5242)
        }
        val trailColor = when {
            shell.bouncedOnce -> Color(0xFF2DC8FF)
            shell.fromPlayer -> Color(0xFFFF7B0F)
            else -> Color(0xFFD92B1C)
        }

        if (shell.trail.size >= 2) {
            val pts = shell.trail.toList()
            for (i in 1 until pts.size) {
                val frac = i.toFloat() / pts.size
                val a = proj.project(pts[i - 1].x, pts[i - 1].y, 20f)
                val b = proj.project(pts[i].x, pts[i].y, 20f)
                drawLine(
                    color = trailColor.copy(alpha = frac * 0.78f),
                    start = a,
                    end = b,
                    strokeWidth = proj.scaleLen(4.8f * frac),
                    cap = StrokeCap.Round
                )
            }
        }

        val head = proj.project(shell.x, shell.y, 20f)
        val shadow = proj.project(shell.x + 8f, shell.y + 6f, 0f)
        drawCircle(Color(0x55000000), radius = proj.scaleLen(4.0f), center = shadow)

        val spd = hypot(shell.vx, shell.vy).coerceAtLeast(1f)
        val nx = shell.vx / spd
        val ny = shell.vy / spd
        val tail = Offset(head.x - nx * proj.scaleLen(13f), head.y - ny * proj.scaleLen(13f))
        drawLine(
            color = coreColor.copy(alpha = 0.55f),
            start = tail,
            end = head,
            strokeWidth = proj.scaleLen(8.5f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(head.x - nx * proj.scaleLen(6.5f), head.y - ny * proj.scaleLen(6.5f)),
            end = head,
            strokeWidth = proj.scaleLen(3.6f),
            cap = StrokeCap.Round
        )
    }

    private fun DrawScope.drawParticles(particles: List<Particle>, proj: CameraProjection) {
        for (i in particles.indices) {
            val p = particles[i]
            val pos = proj.project(p.x, p.y, p.z)
            val alpha = (1f - p.progress).coerceIn(0f, 1f)
            val baseColor = Color(p.colorArgb.toInt()).copy(alpha = alpha)

            when (p.kind) {
                ParticleKind.SHOCKWAVE -> {
                    drawCircle(
                        color = baseColor.copy(alpha = alpha * 0.65f),
                        radius = proj.scaleLen(p.size),
                        center = pos,
                        style = Stroke(width = proj.scaleLen(3.8f * alpha + 1f))
                    )
                }
                ParticleKind.MUZZLE_FLASH -> {
                    val r = proj.scaleLen(p.size)
                    val tip = Offset(pos.x + cos(p.rotation) * r * 1.5f, pos.y + sin(p.rotation) * r * 1.5f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFD875).copy(alpha = alpha), Color(0x88FF6D00).copy(alpha = alpha * 0.6f), Color.Transparent),
                            center = pos,
                            radius = r * 1.35f
                        ),
                        radius = r * 1.35f,
                        center = pos,
                        blendMode = BlendMode.Screen
                    )
                    drawLine(Color(0xFFFFF8D6).copy(alpha = alpha), pos, tip, strokeWidth = r * 0.48f, cap = StrokeCap.Round)
                    drawCircle(Color.White.copy(alpha = alpha), radius = r * 0.42f, center = pos)
                }
                ParticleKind.FIREBALL -> {
                    val r = proj.scaleLen(p.size * (0.55f + p.progress * 0.55f))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = alpha * 0.85f), baseColor, Color.Transparent),
                            center = pos,
                            radius = r
                        ),
                        radius = r,
                        center = pos
                    )
                }
                ParticleKind.SMOKE -> {
                    val r = proj.scaleLen(p.size)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(baseColor.copy(alpha = alpha * 0.78f), baseColor.copy(alpha = alpha * 0.35f), Color.Transparent),
                            center = pos,
                            radius = r
                        ),
                        radius = r,
                        center = pos
                    )
                }
                ParticleKind.EMBER -> {
                    val r = proj.scaleLen(p.size)
                    drawCircle(baseColor.copy(alpha = alpha * 0.45f), radius = r * 2.2f, center = pos, blendMode = BlendMode.Screen)
                    drawCircle(Color(0xFFFFE099).copy(alpha = alpha), radius = r, center = pos)
                }
                ParticleKind.SPARK -> {
                    val len = proj.scaleLen(p.size * 2.2f)
                    val spd = hypot(p.vx, p.vy).coerceAtLeast(1f)
                    val tail = Offset(pos.x - (p.vx / spd) * len, pos.y - (p.vy / spd) * len)
                    drawLine(baseColor, tail, pos, strokeWidth = proj.scaleLen(2.2f), cap = StrokeCap.Round)
                }
                ParticleKind.DEBRIS_BRICK,
                ParticleKind.DEBRIS_CONCRETE,
                ParticleKind.DEBRIS_WOOD,
                ParticleKind.DEBRIS_LEAF -> {
                    val sz = proj.scaleLen(p.size)
                    withTransform({
                        translate(pos.x, pos.y)
                        rotate((p.rotation * 180.0 / PI).toFloat(), Offset.Zero)
                    }) {
                        drawRect(
                            color = baseColor,
                            topLeft = Offset(-sz * 0.5f, -sz * 0.35f),
                            size = Size(sz, sz * 0.7f)
                        )
                    }
                }
            }
        }
    }

    private fun DrawScope.drawFloatingCallouts(engine: GameEngine, proj: CameraProjection) {
        if (engine.callouts.isEmpty()) return
        val native = drawContext.canvas.nativeCanvas
        for (i in engine.callouts.indices) {
            val c = engine.callouts[i]
            val p = (c.age / c.lifetime).coerceIn(0f, 1f)
            val pos = proj.project(c.x, c.y - p * 30f, 42f)
            calloutPaint.color = c.colorArgb.toInt()
            calloutPaint.alpha = ((1f - p) * 255f).toInt().coerceIn(0, 255)
            native.drawText(c.text, pos.x, pos.y, calloutPaint)
        }
    }

    private data class PuddleSpec(val x: Float, val y: Float, val rx: Float, val ry: Float, val angle: Float)
    private data class CrackSpec(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val x2: Float, val y2: Float)
}
