package com.example.game.engine

import com.example.game.model.Obstacle
import com.example.game.model.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

object PhysicsHelpers {
    const val TWO_PI = (PI * 2.0).toFloat()

    fun normalizeAngle(angle: Float): Float {
        var a = angle % TWO_PI
        if (a > PI) a -= TWO_PI
        if (a < -PI) a += TWO_PI
        return a
    }

    fun shortestAngleDelta(from: Float, to: Float): Float = normalizeAngle(to - from)

    fun moveAngleTowards(current: Float, target: Float, maxDelta: Float): Float {
        val diff = shortestAngleDelta(current, target)
        return if (abs(diff) <= maxDelta) target else normalizeAngle(current + if (diff > 0f) maxDelta else -maxDelta)
    }

    /**
     * Resolves overlap between a moving circle (tank) and an axis-aligned obstacle box.
     * Returns adjusted (x, y) position.
     */
    fun resolveCircleVsObstacle(cx: Float, cy: Float, radius: Float, obs: Obstacle): Vec2 {
        val closestX = cx.coerceIn(obs.x, obs.x + obs.width)
        val closestY = cy.coerceIn(obs.y, obs.y + obs.height)
        val dx = cx - closestX
        val dy = cy - closestY
        val distSq = dx * dx + dy * dy
        if (distSq >= radius * radius) return Vec2(cx, cy)

        return if (distSq > 0.0001f) {
            val dist = hypot(dx, dy)
            val push = radius - dist
            Vec2(cx + (dx / dist) * push, cy + (dy / dist) * push)
        } else {
            // Center is inside box; push out along minimum penetration axis
            val penLeft = abs(cx - obs.x)
            val penRight = abs((obs.x + obs.width) - cx)
            val penTop = abs(cy - obs.y)
            val penBottom = abs((obs.y + obs.height) - cy)
            when (min(min(penLeft, penRight), min(penTop, penBottom))) {
                penLeft -> Vec2(obs.x - radius, cy)
                penRight -> Vec2(obs.x + obs.width + radius, cy)
                penTop -> Vec2(cx, obs.y - radius)
                else -> Vec2(cx, obs.y + obs.height + radius)
            }
        }
    }

    data class RayHit(
        val t: Float,
        val hitX: Float,
        val hitY: Float,
        val normalX: Float,
        val normalY: Float
    )

    /**
     * Swept segment vs expanded AABB (Minkowski sum with radius) intersection.
     * Returns exact collision parameter t in [0..1] and surface outward normal for ricochet reflection.
     */
    fun raycastSegmentObstacle(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        radius: Float,
        obs: Obstacle
    ): RayHit? {
        val minX = obs.x - radius
        val maxX = obs.x + obs.width + radius
        val minY = obs.y - radius
        val maxY = obs.y + obs.height + radius

        val dx = x1 - x0
        val dy = y1 - y0

        var tMin = 0f
        var tMax = 1f
        var hitNormalX = 0f
        var hitNormalY = 0f

        // X slab
        if (abs(dx) < 1e-6f) {
            if (x0 < minX || x0 > maxX) return null
        } else {
            val invDx = 1f / dx
            var t1 = (minX - x0) * invDx
            var t2 = (maxX - x0) * invDx
            var nx = -1f
            if (t1 > t2) {
                val tmp = t1
                t1 = t2
                t2 = tmp
                nx = 1f
            }
            if (t1 > tMin) {
                tMin = t1
                hitNormalX = nx
                hitNormalY = 0f
            }
            tMax = min(tMax, t2)
            if (tMin > tMax) return null
        }

        // Y slab
        if (abs(dy) < 1e-6f) {
            if (y0 < minY || y0 > maxY) return null
        } else {
            val invDy = 1f / dy
            var t1 = (minY - y0) * invDy
            var t2 = (maxY - y0) * invDy
            var ny = -1f
            if (t1 > t2) {
                val tmp = t1
                t1 = t2
                t2 = tmp
                ny = 1f
            }
            if (t1 > tMin) {
                tMin = t1
                hitNormalX = 0f
                hitNormalY = ny
            }
            tMax = min(tMax, t2)
            if (tMin > tMax) return null
        }

        if (tMin < 0f || tMin > 1f) return null

        // If started already overlapping, approximate normal from box center
        if (hitNormalX == 0f && hitNormalY == 0f) {
            val ox = x0 - obs.centerX
            val oy = y0 - obs.centerY
            if (abs(ox) / max(1f, obs.width) > abs(oy) / max(1f, obs.height)) {
                hitNormalX = if (ox >= 0f) 1f else -1f
            } else {
                hitNormalY = if (oy >= 0f) 1f else -1f
            }
        }

        return RayHit(
            t = tMin,
            hitX = x0 + dx * tMin,
            hitY = y0 + dy * tMin,
            normalX = hitNormalX,
            normalY = hitNormalY
        )
    }

    fun hasLineOfSight(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        obstacles: List<Obstacle>,
        ignoreDestructibleCrates: Boolean = false
    ): Boolean {
        for (i in obstacles.indices) {
            val obs = obstacles[i]
            if (obs.isDestroyed) continue
            if (ignoreDestructibleCrates && obs.type == com.example.game.model.ObstacleType.WOODEN_CRATE) continue
            if (raycastSegmentObstacle(ax, ay, bx, by, 4f, obs) != null) {
                return false
            }
        }
        return true
    }

    fun angleTo(fromX: Float, fromY: Float, toX: Float, toY: Float): Float =
        atan2(toY - fromY, toX - fromX)
}
