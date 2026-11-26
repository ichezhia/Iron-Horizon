package com.example.game.engine

import com.example.game.model.AiDifficulty
import com.example.game.model.EnemyArchetype
import com.example.game.model.Obstacle
import com.example.game.model.Tank
import com.example.game.model.Vec2
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Tactical AI controller scaled across four difficulty tiers (Easy, Medium, Hard, Expert):
 * - Easy: Slow patrol, shorter detection range, slow turret tracking, wide aim spread, long reactions
 * - Medium: Balanced urban maneuvering, occasional flanking, realistic aim spread & fair delays
 * - Hard: Coordinated flanking, fast turret tracking, tight accuracy
 * - Expert: Aggressive pursuit, predictive lead aiming, rapid reactions
 */
class EnemyAi {

    fun updateEnemy(
        enemy: Tank,
        player: Tank,
        allTanks: List<Tank>,
        obstacles: List<Obstacle>,
        arenaWidth: Float,
        arenaHeight: Float,
        difficulty: AiDifficulty,
        dt: Float,
        onRequestFire: (Tank, Float) -> Unit
    ) {
        if (!enemy.isAlive || !player.isAlive) return

        val toPlayerX = player.x - enemy.x
        val toPlayerY = player.y - enemy.y
        val distToPlayer = hypot(toPlayerX, toPlayerY).coerceAtLeast(1f)
        val hasLos = PhysicsHelpers.hasLineOfSight(
            enemy.x, enemy.y, player.x, player.y, obstacles, ignoreDestructibleCrates = true
        )

        // Detection check: become alerted when player enters detection radius (or hits the tank)
        val withinDetect = distToPlayer <= difficulty.detectionRange
        if (hasLos && withinDetect) {
            enemy.aiAlerted = true
        } else if (distToPlayer > difficulty.detectionRange * 1.45f && difficulty == AiDifficulty.EASY) {
            enemy.aiAlerted = false
        }

        // Update repath / patrol / flank cadence
        enemy.aiRepathTimer -= dt
        if (enemy.aiRepathTimer <= 0f) {
            enemy.aiRepathTimer = when (difficulty) {
                AiDifficulty.EASY -> 2.4f + Random.nextFloat() * 1.8f
                AiDifficulty.MEDIUM -> 1.6f + Random.nextFloat() * 1.5f
                AiDifficulty.HARD -> 1.15f + Random.nextFloat() * 1.1f
                AiDifficulty.EXPERT -> 0.85f + Random.nextFloat() * 0.8f
            }
            if (Random.nextFloat() < difficulty.flankChance) {
                enemy.aiStrafeDir = -enemy.aiStrafeDir
            }

            if (!enemy.aiAlerted && !hasLos) {
                // Casual patrol around arena streets while player is undetected
                val patrolAngle = enemy.hullAngle + (Random.nextFloat() - 0.5f) * 1.8f
                val patrolStep = 210f
                enemy.aiTargetX = (enemy.x + cos(patrolAngle) * patrolStep).coerceIn(120f, arenaWidth - 120f)
                enemy.aiTargetY = (enemy.y + sin(patrolAngle) * patrolStep).coerceIn(120f, arenaHeight - 120f)
            } else if (!hasLos || distToPlayer > difficulty.detectionRange * 0.85f) {
                // Flank or pursue toward player
                val flankOffset = if (Random.nextFloat() < difficulty.flankChance) {
                    enemy.aiStrafeDir * (0.42f + Random.nextFloat() * 0.45f)
                } else {
                    0f
                }
                val approachAngle = atan2(toPlayerY, toPlayerX) + flankOffset
                val step = 230f
                enemy.aiTargetX = (enemy.x + cos(approachAngle) * step).coerceIn(110f, arenaWidth - 110f)
                enemy.aiTargetY = (enemy.y + sin(approachAngle) * step).coerceIn(110f, arenaHeight - 110f)
            } else {
                enemy.aiTargetX = player.x
                enemy.aiTargetY = player.y
            }
        }

        val preferredMin = when (enemy.archetype) {
            EnemyArchetype.SCOUT -> 165f
            EnemyArchetype.VANGUARD -> 220f
            EnemyArchetype.JUGGERNAUT -> 255f
            EnemyArchetype.STRIKER -> 285f
        }
        val preferredMax = preferredMin + 140f

        var desireX: Float
        var desireY: Float
        if (hasLos && withinDetect && distToPlayer in preferredMin..preferredMax) {
            if (difficulty == AiDifficulty.EASY) {
                // Easy tanks mostly hold position or drift slowly
                val drift = 0.35f * enemy.aiStrafeDir
                desireX = -toPlayerY / distToPlayer * drift
                desireY = toPlayerX / distToPlayer * drift
            } else {
                // Strafe / flank orbit around player
                desireX = -toPlayerY / distToPlayer * enemy.aiStrafeDir
                desireY = toPlayerX / distToPlayer * enemy.aiStrafeDir
            }
        } else if (hasLos && withinDetect && distToPlayer < preferredMin) {
            desireX = (-toPlayerX / distToPlayer) * 0.7f + (-toPlayerY / distToPlayer) * 0.55f * enemy.aiStrafeDir
            desireY = (-toPlayerY / distToPlayer) * 0.7f + (toPlayerX / distToPlayer) * 0.55f * enemy.aiStrafeDir
        } else {
            val tx = if (hasLos && enemy.aiAlerted) player.x else enemy.aiTargetX
            val ty = if (hasLos && enemy.aiAlerted) player.y else enemy.aiTargetY
            val dir = Vec2(tx - enemy.x, ty - enemy.y).normalized()
            desireX = dir.x
            desireY = dir.y
        }

        // Multi-whisker obstacle avoidance
        val feelerLen = 88f
        val baseAngle = atan2(desireY, desireX)
        val avoid = computeObstacleAvoidance(enemy, baseAngle, feelerLen, obstacles, arenaWidth, arenaHeight)
        desireX += avoid.x * 1.9f
        desireY += avoid.y * 1.9f

        // Squad separation so enemy tanks spread out around corners
        for (other in allTanks) {
            if (other.id == enemy.id || !other.isAlive || other.isPlayer) continue
            val sx = enemy.x - other.x
            val sy = enemy.y - other.y
            val d = hypot(sx, sy)
            if (d in 1f..95f) {
                val weight = (95f - d) / 95f
                desireX += (sx / d) * weight * 1.4f
                desireY += (sy / d) * weight * 1.4f
            }
        }

        val desiredAngle = atan2(desireY, desireX)
        enemy.hullAngle = PhysicsHelpers.moveAngleTowards(
            enemy.hullAngle,
            desiredAngle,
            enemy.hullTurnSpeed * (0.7f + difficulty.speedScale * 0.35f) * dt
        )

        val headingError = abs(PhysicsHelpers.shortestAngleDelta(enemy.hullAngle, desiredAngle))
        val patrolFactor = if (!enemy.aiAlerted && difficulty == AiDifficulty.EASY) 0.65f else 1.0f
        val throttle = (if (headingError > 1.25f) 0.25f else if (headingError > 0.65f) 0.65f else 1.0f) * patrolFactor
        enemy.speed = enemy.maxSpeed * difficulty.speedScale * throttle

        // Independent turret tracking scaled by difficulty + predictive lead aiming
        val archetypeLeadBonus = when (enemy.archetype) {
            EnemyArchetype.STRIKER -> 1.15f
            EnemyArchetype.VANGUARD -> 0.9f
            else -> 0.7f
        }
        val leadTime = ((distToPlayer / 600f) * difficulty.leadFactor * archetypeLeadBonus).coerceAtMost(0.55f)
        val aimX = player.x + cos(player.hullAngle) * player.speed * leadTime
        val aimY = player.y + sin(player.hullAngle) * player.speed * leadTime
        val targetTurretAngle = if ((hasLos && withinDetect) || (enemy.aiAlerted && distToPlayer < difficulty.detectionRange * 1.1f)) {
            PhysicsHelpers.angleTo(enemy.x, enemy.y, aimX, aimY)
        } else {
            enemy.hullAngle
        }

        enemy.turretAngle = PhysicsHelpers.moveAngleTowards(
            enemy.turretAngle,
            targetTurretAngle,
            enemy.turretTurnSpeed * difficulty.turretTurnScale * dt
        )

        // Firing logic with difficulty-scaled reaction delay and accuracy spread
        if (hasLos && withinDetect) {
            enemy.aiFireDelay = (enemy.aiFireDelay - dt).coerceAtLeast(0f)
        } else {
            // Reset partial reaction delay when player breaks line of sight behind a building!
            val minReset = difficulty.reactionMin * 0.75f
            if (enemy.aiFireDelay < minReset) {
                enemy.aiFireDelay = minReset
            }
        }

        val aimError = abs(PhysicsHelpers.shortestAngleDelta(enemy.turretAngle, targetTurretAngle))
        val aimThreshold = when (difficulty) {
            AiDifficulty.EASY -> 0.24f
            AiDifficulty.MEDIUM -> 0.18f
            AiDifficulty.HARD -> 0.14f
            AiDifficulty.EXPERT -> 0.10f
        }

        if (hasLos && withinDetect && aimError < aimThreshold && enemy.reloadTimer <= 0f && enemy.aiFireDelay <= 0f) {
            val spreadOffset = (Random.nextFloat() * 2f - 1f) * difficulty.aimSpreadRad
            onRequestFire(enemy, spreadOffset)
            enemy.aiFireDelay = difficulty.reactionMin + Random.nextFloat() * (difficulty.reactionMax - difficulty.reactionMin)
        }
    }

    private fun computeObstacleAvoidance(
        tank: Tank,
        forwardAngle: Float,
        feelerLen: Float,
        obstacles: List<Obstacle>,
        arenaWidth: Float,
        arenaHeight: Float
    ): Vec2 {
        var steerX = 0f
        var steerY = 0f

        val margin = 95f
        if (tank.x < margin) steerX += (margin - tank.x) / margin
        if (tank.x > arenaWidth - margin) steerX -= (tank.x - (arenaWidth - margin)) / margin
        if (tank.y < margin) steerY += (margin - tank.y) / margin
        if (tank.y > arenaHeight - margin) steerY -= (tank.y - (arenaHeight - margin)) / margin

        val whiskerOffsets = floatArrayOf(0f, -0.58f, 0.58f, -1.15f, 1.15f)
        for (offset in whiskerOffsets) {
            val angle = forwardAngle + offset
            val ex = tank.x + cos(angle) * feelerLen
            val ey = tank.y + sin(angle) * feelerLen
            var closestHit: PhysicsHelpers.RayHit? = null
            for (i in obstacles.indices) {
                val obs = obstacles[i]
                if (obs.isDestroyed) continue
                val hit = PhysicsHelpers.raycastSegmentObstacle(
                    tank.x, tank.y, ex, ey, tank.radius * 0.9f, obs
                )
                if (hit != null && (closestHit == null || hit.t < closestHit.t)) {
                    closestHit = hit
                }
            }
            if (closestHit != null) {
                val urgency = (1f - closestHit.t).coerceIn(0.15f, 1f)
                steerX += closestHit.normalX * urgency
                steerY += closestHit.normalY * urgency
                if (offset == 0f) {
                    val slideAngle = forwardAngle + tank.aiStrafeDir * 1.4f
                    steerX += cos(slideAngle) * urgency * 0.7f
                    steerY += sin(slideAngle) * urgency * 0.7f
                }
            }
        }
        return Vec2(steerX, steerY)
    }
}
