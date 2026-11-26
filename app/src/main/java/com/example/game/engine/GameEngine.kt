package com.example.game.engine

import com.example.game.audio.SoundEngine
import com.example.game.map.CombatCatalog
import com.example.game.model.AiDifficulty
import com.example.game.model.ArenaMapData
import com.example.game.model.DecalKind
import com.example.game.model.DynamicPointLight
import com.example.game.model.EnemyArchetype
import com.example.game.model.FloatingCallout
import com.example.game.model.GroundDecal
import com.example.game.model.HudUiState
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleType
import com.example.game.model.Particle
import com.example.game.model.ParticleKind
import com.example.game.model.Pickup
import com.example.game.model.PickupType
import com.example.game.model.Shell
import com.example.game.model.Tank
import com.example.game.model.TreadMark
import com.example.game.model.Vec2
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Core real-time simulation engine for Iron Horizon.
 * Features:
 * - Rapid semi-auto / burst firing (0.15s shot cooldown) with 10-round magazine & 2.0s auto-reload
 * - Tactical Auto-Aim Target Lock with instant turret snap, continuous tracking, and manual joystick override
 * - 4-tier AI difficulty scaling (Easy, Medium, Hard, Expert)
 * - Dynamic point-light emissions, thick dark smoke plumes, and lingering embers
 */
class GameEngine(
    private val soundEngine: SoundEngine? = null,
    difficulty: AiDifficulty = AiDifficulty.MEDIUM
) {
    private val enemyAi = EnemyAi()

    var difficulty: AiDifficulty = difficulty
        private set

    lateinit var map: ArenaMapData
        private set

    lateinit var player: Tank
        private set

    val enemies = mutableListOf<Tank>()
    val obstacles = mutableListOf<Obstacle>()
    val shells = mutableListOf<Shell>()
    val particles = mutableListOf<Particle>()
    val pointLights = mutableListOf<DynamicPointLight>()
    val decals = mutableListOf<GroundDecal>()
    val treadMarks = mutableListOf<TreadMark>()
    val pickups = mutableListOf<Pickup>()
    val callouts = mutableListOf<FloatingCallout>()

    // Live control inputs from virtual joysticks & fire button
    @Volatile var moveInputX: Float = 0f
    @Volatile var moveInputY: Float = 0f
    @Volatile var aimInputX: Float = 0f
    @Volatile var aimInputY: Float = 0f
    @Volatile var firePressed: Boolean = false

    // Target Lock state
    var lockedTargetId: Int? = null
        private set

    // Camera & juice state
    var cameraX: Float = 0f
        private set
    var cameraY: Float = 0f
        private set
    var shakeIntensity: Float = 0f
        private set
    var shakeOffsetX: Float = 0f
        private set
    var shakeOffsetY: Float = 0f
        private set
    var worldTime: Float = 0f
        private set

    // Match progression state
    var wave: Int = 1
        private set
    var totalWaveEnemies: Int = 3
        private set
    var score: Int = 0
        private set
    var killsTotal: Int = 0
        private set
    var ricochetKills: Int = 0
        private set
    var isPaused: Boolean = false
    var isGameOver: Boolean = false
        private set

    private var elapsedTime: Float = 0f
    private var nextEntityId: Int = 100
    private var waveTransitionTimer: Float = 0f
    private var pendingNextWave: Boolean = false
    private var bannerText: String? = null
    private var bannerTimer: Float = 0f

    init {
        resetMatch(difficulty)
    }

    fun resetMatch(newDifficulty: AiDifficulty = this.difficulty) {
        difficulty = newDifficulty
        map = CombatCatalog.buildAbandonedTown()
        obstacles.clear()
        obstacles.addAll(map.obstacles.map { it.copy() })
        enemies.clear()
        shells.clear()
        particles.clear()
        pointLights.clear()
        decals.clear()
        treadMarks.clear()
        pickups.clear()
        callouts.clear()
        lockedTargetId = null

        player = Tank(
            id = 1,
            isPlayer = true,
            x = map.playerSpawn.x,
            y = map.playerSpawn.y,
            radius = 23f,
            hullAngle = 0f,
            turretAngle = 0f,
            maxSpeed = 195f,
            hullTurnSpeed = 4.8f,
            turretTurnSpeed = 9.2f,
            hp = 100,
            maxHp = 100,
            reloadDuration = 0.15f,     // Rapid 0.15s firing interval
            magazineCapacity = 10,      // 10-round magazine
            ammoInMag = 10,
            magReloadDuration = 2.0f    // 2.0s magazine reload when depleted
        )

        cameraX = player.x
        cameraY = player.y
        shakeIntensity = 0f
        worldTime = 0f
        elapsedTime = 0f
        wave = 1
        score = 0
        killsTotal = 0
        ricochetKills = 0
        isPaused = false
        isGameOver = false
        pendingNextWave = false
        waveTransitionTimer = 0f

        spawnWave(1)
    }

    fun requestFireOnce() {
        if (!isPaused && !isGameOver && player.isAlive) {
            tryFireTank(player, aimSpreadRad = 0f)
        }
    }

    /**
     * Activates tactical Auto-Aim Target Lock:
     * Prioritizes the closest enemy tank within direct line-of-sight; falls back to closest enemy overall.
     * Instantly snaps the player's turret to the target and tracks it until killed or manually overridden.
     */
    fun activateTargetLock(): Boolean {
        if (isPaused || isGameOver || !player.isAlive) return false
        val aliveEnemies = enemies.filter { it.isAlive }
        if (aliveEnemies.isEmpty()) {
            lockedTargetId = null
            return false
        }

        val losEnemies = aliveEnemies.filter { enemy ->
            hasDirectLosForPlayer(enemy.x, enemy.y)
        }
        val pool = if (losEnemies.isNotEmpty()) losEnemies else aliveEnemies
        val closest = pool.minByOrNull { hypot(it.x - player.x, it.y - player.y) } ?: return false

        lockedTargetId = closest.id
        // Instant tactical turret snap onto locked target
        player.turretAngle = PhysicsHelpers.angleTo(player.x, player.y, closest.x, closest.y)
        soundEngine?.playTargetLock()
        return true
    }

    fun clearTargetLock() {
        lockedTargetId = null
    }

    fun getLockedTarget(): Tank? {
        val id = lockedTargetId ?: return null
        val target = enemies.firstOrNull { it.id == id && it.isAlive }
        if (target == null) lockedTargetId = null
        return target
    }

    fun hasDirectLosForPlayer(targetX: Float, targetY: Float): Boolean {
        for (i in obstacles.indices) {
            val obs = obstacles[i]
            if (!obs.blocksLineOfSight) continue
            if (PhysicsHelpers.raycastSegmentObstacle(player.x, player.y, targetX, targetY, 3f, obs) != null) {
                return false
            }
        }
        return true
    }

    fun buildHudState(tiltEnabled: Boolean, audioEnabled: Boolean): HudUiState {
        return HudUiState(
            playerHp = player.hp.coerceAtLeast(0),
            playerMaxHp = player.maxHp,
            ammoInMag = player.ammoInMag,
            magazineCapacity = player.magazineCapacity,
            isReloadingMag = player.isReloadingMag,
            magReloadProgress = player.magReloadProgress,
            shotCooldownProgress = if (player.reloadDuration > 0f) {
                (1f - (player.reloadTimer / player.reloadDuration)).coerceIn(0f, 1f)
            } else {
                1f
            },
            hasTargetLock = getLockedTarget() != null,
            overchargeActive = player.overchargeTimer > 0f,
            difficulty = difficulty,
            wave = wave,
            enemiesRemaining = enemies.count { it.isAlive },
            totalWaveEnemies = totalWaveEnemies,
            score = score,
            elapsedSeconds = elapsedTime.toInt(),
            isPaused = isPaused,
            isGameOver = isGameOver,
            waveBannerText = if (bannerTimer > 0f) bannerText else null,
            tiltEnabled = tiltEnabled,
            audioEnabled = audioEnabled,
            killsTotal = killsTotal,
            ricochetKills = ricochetKills
        )
    }

    fun step(rawDt: Float) {
        if (isPaused) return
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        worldTime += dt

        if (bannerTimer > 0f) {
            bannerTimer = (bannerTimer - dt).coerceAtLeast(0f)
        }

        if (!isGameOver) {
            elapsedTime += dt
            updatePlayer(dt)
            updateEnemies(dt)
            resolveTankVsTankCollisions()
            updatePickups(dt)
            checkWaveProgression(dt)
        }

        updateShells(dt)
        updateObstacles(dt)
        updateParticlesAndLights(dt)
        updateTreadsAndCallouts(dt)
        updateCamera(dt)
    }

    private fun updatePlayer(dt: Float) {
        if (!player.isAlive) return

        // Update rapid-fire shot cooldown
        player.reloadTimer = (player.reloadTimer - dt).coerceAtLeast(0f)
        player.recoilOffset = (player.recoilOffset - dt * 34f).coerceAtLeast(0f)
        player.hitFlash = (player.hitFlash - dt * 5f).coerceAtLeast(0f)

        if (player.overchargeTimer > 0f) {
            player.overchargeTimer = (player.overchargeTimer - dt).coerceAtLeast(0f)
        }

        // Update 2.0s magazine reload when depleted
        if (player.magReloadTimer > 0f) {
            val reloadRate = if (player.overchargeTimer > 0f) 1.55f else 1.0f
            player.magReloadTimer = (player.magReloadTimer - dt * reloadRate).coerceAtLeast(0f)
            if (player.magReloadTimer <= 0f) {
                player.ammoInMag = player.magazineCapacity
                soundEngine?.playReloadComplete()
            }
        }

        // Drive & steer chassis from left joystick
        val moveMag = hypot(moveInputX, moveInputY).coerceAtMost(1f)
        if (moveMag > 0.10f) {
            val targetAngle = atan2(moveInputY, moveInputX)
            player.hullAngle = PhysicsHelpers.moveAngleTowards(
                player.hullAngle,
                targetAngle,
                player.hullTurnSpeed * dt
            )
            val alignment = cos(PhysicsHelpers.shortestAngleDelta(player.hullAngle, targetAngle)).coerceIn(0.25f, 1f)
            player.speed = player.maxSpeed * moveMag * alignment
            moveTankWithCollision(player, dt)
        } else {
            player.speed *= (1f - (dt * 10f).coerceAtMost(1f))
            if (kotlin.math.abs(player.speed) > 4f) {
                moveTankWithCollision(player, dt)
            } else {
                player.speed = 0f
            }
        }

        // Independent 360-degree upper turret rotation OR continuous Target Lock tracking
        val aimMag = hypot(aimInputX, aimInputY)
        if (aimMag > 0.15f) {
            // Manual right-joystick movement smoothly overrides auto-aim lock
            lockedTargetId = null
            val targetTurret = atan2(aimInputY, aimInputX)
            player.turretAngle = PhysicsHelpers.moveAngleTowards(
                player.turretAngle,
                targetTurret,
                player.turretTurnSpeed * dt
            )
        } else {
            val locked = getLockedTarget()
            if (locked != null) {
                val lockAngle = PhysicsHelpers.angleTo(player.x, player.y, locked.x, locked.y)
                player.turretAngle = PhysicsHelpers.moveAngleTowards(
                    player.turretAngle,
                    lockAngle,
                    16f * dt
                )
            }
        }

        // Rapid burst firing while fire button is held (0.15s interval until magazine empties)
        if (firePressed && !player.isReloadingMag && player.reloadTimer <= 0f && player.ammoInMag > 0) {
            tryFireTank(player, aimSpreadRad = 0f)
        }
    }

    private fun updateEnemies(dt: Float) {
        val allTanks = ArrayList<Tank>(enemies.size + 1)
        allTanks.add(player)
        allTanks.addAll(enemies)

        for (i in enemies.indices) {
            val enemy = enemies[i]
            if (!enemy.isAlive) continue
            enemy.reloadTimer = (enemy.reloadTimer - dt).coerceAtLeast(0f)
            enemy.recoilOffset = (enemy.recoilOffset - dt * 24f).coerceAtLeast(0f)
            enemy.hitFlash = (enemy.hitFlash - dt * 5f).coerceAtLeast(0f)

            enemyAi.updateEnemy(
                enemy = enemy,
                player = player,
                allTanks = allTanks,
                obstacles = obstacles,
                arenaWidth = map.width,
                arenaHeight = map.height,
                difficulty = difficulty,
                dt = dt,
                onRequestFire = { shooter, spread -> tryFireTank(shooter, aimSpreadRad = spread) }
            )
            moveTankWithCollision(enemy, dt)
        }
    }

    private fun moveTankWithCollision(tank: Tank, dt: Float) {
        val dx = cos(tank.hullAngle) * tank.speed * dt
        val dy = sin(tank.hullAngle) * tank.speed * dt
        tank.x = (tank.x + dx).coerceIn(tank.radius + 14f, map.width - tank.radius - 14f)
        tank.y = (tank.y + dy).coerceIn(tank.radius + 14f, map.height - tank.radius - 14f)

        val distMoved = hypot(dx, dy)
        tank.treadPhase += distMoved * 0.22f
        tank.treadEmitAccum += distMoved
        if (tank.treadEmitAccum >= 16f) {
            tank.treadEmitAccum = 0f
            treadMarks.add(TreadMark(tank.x, tank.y, tank.hullAngle, tank.radius * 0.68f))
            if (treadMarks.size > 260) {
                treadMarks.removeAt(0)
            }
        }

        for (i in obstacles.indices) {
            val obs = obstacles[i]
            if (obs.isDestroyed) continue
            val resolved = PhysicsHelpers.resolveCircleVsObstacle(tank.x, tank.y, tank.radius, obs)
            tank.x = resolved.x
            tank.y = resolved.y
        }
    }

    private fun resolveTankVsTankCollisions() {
        val active = mutableListOf<Tank>()
        if (player.isAlive) active.add(player)
        for (e in enemies) if (e.isAlive) active.add(e)

        for (i in 0 until active.size) {
            for (j in i + 1 until active.size) {
                val a = active[i]
                val b = active[j]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val minDist = a.radius + b.radius
                val distSq = dx * dx + dy * dy
                if (distSq < minDist * minDist && distSq > 0.001f) {
                    val dist = hypot(dx, dy)
                    val overlap = (minDist - dist) * 0.5f
                    val nx = dx / dist
                    val ny = dy / dist
                    a.x = (a.x - nx * overlap).coerceIn(a.radius + 14f, map.width - a.radius - 14f)
                    a.y = (a.y - ny * overlap).coerceIn(a.radius + 14f, map.height - a.radius - 14f)
                    b.x = (b.x + nx * overlap).coerceIn(b.radius + 14f, map.width - b.radius - 14f)
                    b.y = (b.y + ny * overlap).coerceIn(b.radius + 14f, map.height - b.radius - 14f)
                }
            }
        }
    }

    private fun tryFireTank(tank: Tank, aimSpreadRad: Float) {
        if (tank.reloadTimer > 0f || !tank.isAlive) return
        if (tank.isPlayer && (tank.isReloadingMag || tank.ammoInMag <= 0)) return

        if (tank.isPlayer) {
            tank.reloadTimer = if (tank.overchargeTimer > 0f) 0.12f else tank.reloadDuration
            tank.ammoInMag = (tank.ammoInMag - 1).coerceAtLeast(0)
            if (tank.ammoInMag == 0) {
                tank.magReloadTimer = tank.magReloadDuration
            }
        } else {
            tank.reloadTimer = tank.reloadDuration * difficulty.reloadScale
        }

        tank.recoilOffset = 7.5f
        tank.lastFiredWorldTime = worldTime

        val fireAngle = tank.turretAngle + aimSpreadRad
        val barrelLen = tank.radius + 18f
        val muzzleX = tank.x + cos(fireAngle) * barrelLen
        val muzzleY = tank.y + sin(fireAngle) * barrelLen

        val shellSpeed = when {
            tank.isPlayer && tank.overchargeTimer > 0f -> 810f
            tank.isPlayer -> 720f
            tank.archetype == EnemyArchetype.STRIKER -> 650f
            tank.archetype == EnemyArchetype.JUGGERNAUT -> 520f
            else -> 560f
        }
        // Balanced per-shell damage for rapid 10-round player magazine
        val damage = when {
            tank.isPlayer && tank.overchargeTimer > 0f -> 30
            tank.isPlayer -> 22
            tank.archetype == EnemyArchetype.JUGGERNAUT -> 22
            tank.archetype == EnemyArchetype.STRIKER -> 16
            else -> 13
        }

        val shell = Shell(
            id = nextEntityId++,
            ownerId = tank.id,
            fromPlayer = tank.isPlayer,
            x = muzzleX,
            y = muzzleY,
            vx = cos(fireAngle) * shellSpeed,
            vy = sin(fireAngle) * shellSpeed,
            damage = damage,
            bouncesRemaining = 1
        )
        shell.trail.addLast(Vec2(muzzleX, muzzleY))
        shells.add(shell)

        spawnMuzzleFlash(muzzleX, muzzleY, fireAngle)
        if (tank.isPlayer) {
            addShake(3.2f)
            soundEngine?.playPlayerCannon()
        } else {
            soundEngine?.playEnemyCannon()
        }
    }

    private fun updateShells(dt: Float) {
        val iterator = shells.iterator()
        while (iterator.hasNext()) {
            val shell = iterator.next()
            shell.lifeRemaining -= dt
            if (shell.lifeRemaining <= 0f) {
                iterator.remove()
                continue
            }

            val oldX = shell.x
            val oldY = shell.y
            val newX = oldX + shell.vx * dt
            val newY = oldY + shell.vy * dt

            if (newX < 8f || newX > map.width - 8f || newY < 8f || newY > map.height - 8f) {
                spawnImpactSparks(newX.coerceIn(10f, map.width - 10f), newY.coerceIn(10f, map.height - 10f), 10)
                iterator.remove()
                continue
            }

            // 1. Check swept collision against intact obstacles
            var closestObs: Obstacle? = null
            var closestHit: PhysicsHelpers.RayHit? = null
            for (i in obstacles.indices) {
                val obs = obstacles[i]
                if (obs.isDestroyed) continue
                val hit = PhysicsHelpers.raycastSegmentObstacle(oldX, oldY, newX, newY, shell.radius, obs)
                if (hit != null && (closestHit == null || hit.t < closestHit.t)) {
                    closestHit = hit
                    closestObs = obs
                }
            }

            if (closestObs != null && closestHit != null) {
                if (closestObs.ricochetSurface && shell.bouncesRemaining > 0) {
                    val dot = shell.vx * closestHit.normalX + shell.vy * closestHit.normalY
                    shell.vx = (shell.vx - 2f * dot * closestHit.normalX) * 0.96f
                    shell.vy = (shell.vy - 2f * dot * closestHit.normalY) * 0.96f
                    shell.x = closestHit.hitX + closestHit.normalX * 3f
                    shell.y = closestHit.hitY + closestHit.normalY * 3f
                    shell.bouncesRemaining -= 1
                    shell.bouncedOnce = true
                    closestObs.hitFlash = 1f
                    recordTrail(shell)
                    spawnRicochetSparks(closestHit.hitX, closestHit.hitY, closestHit.normalX, closestHit.normalY)
                    soundEngine?.playRicochet()
                    continue
                } else {
                    handleObstacleHit(closestObs, closestHit.hitX, closestHit.hitY, shell.damage, shell.fromPlayer)
                    iterator.remove()
                    continue
                }
            }

            // 2. Check collision against tanks
            var hitTank: Tank? = null
            if (shell.fromPlayer) {
                for (enemy in enemies) {
                    if (!enemy.isAlive) continue
                    if (segmentHitsCircle(oldX, oldY, newX, newY, enemy.x, enemy.y, enemy.radius + shell.radius)) {
                        hitTank = enemy
                        break
                    }
                }
            } else if (player.isAlive) {
                if (segmentHitsCircle(oldX, oldY, newX, newY, player.x, player.y, player.radius + shell.radius)) {
                    hitTank = player
                }
            }

            if (hitTank != null) {
                handleTankHit(hitTank, shell)
                iterator.remove()
                continue
            }

            shell.x = newX
            shell.y = newY
            recordTrail(shell)
        }
    }

    private fun recordTrail(shell: Shell) {
        shell.trail.addLast(Vec2(shell.x, shell.y))
        if (shell.trail.size > 12) {
            shell.trail.removeFirst()
        }
    }

    private fun handleObstacleHit(obs: Obstacle, hitX: Float, hitY: Float, damage: Int, fromPlayer: Boolean) {
        obs.hitFlash = 1f
        addDecal(DecalKind.SCORCH, hitX, hitY, 16f + Random.nextFloat() * 7f, Random.nextFloat() * 6.28f, 0.78f)
        addPointLight(hitX, hitY, 68f, 0xFFFF8C2BL, lifetime = 0.16f, peakAlpha = 0.45f)

        if (!obs.destructible) {
            spawnImpactSparks(hitX, hitY, 12)
            soundEngine?.playRicochet()
            return
        }

        obs.hp -= damage
        spawnObstacleHitParticles(obs.type, hitX, hitY, destroyed = obs.isDestroyed)

        if (obs.isDestroyed) {
            val decalKind = when (obs.type) {
                ObstacleType.WOODEN_CRATE -> DecalKind.RUBBLE_WOOD
                ObstacleType.CONCRETE_BARRICADE, ObstacleType.FOUNTAIN_MONUMENT -> DecalKind.RUBBLE_CONCRETE
                else -> DecalKind.RUBBLE_BRICK
            }
            addDecal(
                decalKind,
                obs.centerX,
                obs.centerY,
                maxOf(obs.width, obs.height) * 0.52f,
                Random.nextFloat() * 6.28f,
                0.94f
            )
            addDecal(DecalKind.SCORCH, obs.centerX, obs.centerY, maxOf(obs.width, obs.height) * 0.48f, 0f, 0.90f)
            spawnExplosion(obs.centerX, obs.centerY, scale = if (obs.type == ObstacleType.BRICK_BUILDING) 1.45f else 0.85f)
            soundEngine?.playCrumble()
            addShake(if (obs.type == ObstacleType.BRICK_BUILDING) 12f else 5.5f)

            if (fromPlayer) {
                val bonus = when (obs.type) {
                    ObstacleType.WOODEN_CRATE -> 25
                    ObstacleType.CONCRETE_BARRICADE -> 35
                    ObstacleType.BRICK_WALL -> 45
                    ObstacleType.BRICK_BUILDING -> 80
                    else -> 20
                }
                score += bonus
            }

            if (obs.type == ObstacleType.WOODEN_CRATE && Random.nextFloat() < 0.55f) {
                val type = if (player.hp < 75 && Random.nextFloat() < 0.72f) {
                    PickupType.REPAIR_KIT
                } else {
                    PickupType.OVERCHARGE
                }
                pickups.add(Pickup(nextEntityId++, type, obs.centerX, obs.centerY))
            }
        } else {
            soundEngine?.playCrumble()
        }
    }

    private fun handleTankHit(target: Tank, shell: Shell) {
        target.hp = (target.hp - shell.damage).coerceAtLeast(0)
        target.hitFlash = 1f
        if (!target.isPlayer) {
            target.aiAlerted = true
        }
        spawnExplosion(shell.x, shell.y, scale = 0.62f)

        val speed = hypot(shell.vx, shell.vy).coerceAtLeast(1f)
        target.x = (target.x + (shell.vx / speed) * 5f).coerceIn(target.radius + 14f, map.width - target.radius - 14f)
        target.y = (target.y + (shell.vy / speed) * 5f).coerceIn(target.radius + 14f, map.height - target.radius - 14f)

        if (!target.isAlive) {
            if (lockedTargetId == target.id) {
                lockedTargetId = null
            }
            spawnExplosion(target.x, target.y, scale = 1.75f)
            addDecal(DecalKind.SCORCH, target.x, target.y, 46f, Random.nextFloat() * 6.28f, 0.96f)
            addDecal(DecalKind.TANK_WRECK, target.x, target.y, 28f, target.hullAngle, 0.96f)
            addShake(if (target.isPlayer) 20f else 13f)
            soundEngine?.playTankExplosion(isPlayerHit = target.isPlayer)

            if (target.isPlayer) {
                isGameOver = true
            } else {
                killsTotal++
                val basePoints = when (target.archetype) {
                    EnemyArchetype.SCOUT -> 120
                    EnemyArchetype.VANGUARD -> 150
                    EnemyArchetype.STRIKER -> 200
                    EnemyArchetype.JUGGERNAUT -> 260
                }
                val ricochetBonus = if (shell.bouncedOnce) 100 else 0
                val totalPoints = ((basePoints + ricochetBonus) * difficulty.scoreMultiplier).toInt()
                score += totalPoints

                if (shell.bouncedOnce) {
                    ricochetKills++
                    callouts.add(
                        FloatingCallout("RICOCHET +$totalPoints!", target.x, target.y - 24f, 0xFF66F0FFL)
                    )
                } else {
                    callouts.add(
                        FloatingCallout("+$totalPoints", target.x, target.y - 20f, 0xFFFFC857L)
                    )
                }
            }
        } else {
            addShake(if (target.isPlayer) 8f else 3.5f)
            if (target.isPlayer) {
                soundEngine?.playTankExplosion(isPlayerHit = true)
            } else {
                soundEngine?.playCrumble()
            }
        }
    }

    private fun updatePickups(dt: Float) {
        val it = pickups.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.age += dt
            if (p.isExpired) {
                it.remove()
                continue
            }
            if (player.isAlive && hypot(player.x - p.x, player.y - p.y) < player.radius + 20f) {
                when (p.type) {
                    PickupType.REPAIR_KIT -> {
                        val healed = (player.maxHp - player.hp).coerceAtMost(30)
                        player.hp = (player.hp + 30).coerceAtMost(player.maxHp)
                        callouts.add(FloatingCallout("+$healed HULL", p.x, p.y - 20f, 0xFF3FD684L))
                    }
                    PickupType.OVERCHARGE -> {
                        player.overchargeTimer = 8f
                        player.ammoInMag = player.magazineCapacity
                        player.magReloadTimer = 0f
                        callouts.add(FloatingCallout("OVERCHARGE!", p.x, p.y - 20f, 0xFFFFB703L))
                    }
                }
                soundEngine?.playPickup()
                it.remove()
            }
        }
    }

    private fun checkWaveProgression(dt: Float) {
        val aliveEnemies = enemies.count { it.isAlive }
        if (aliveEnemies == 0 && !pendingNextWave) {
            pendingNextWave = true
            waveTransitionTimer = 2.1f
            val waveBonus = (wave * 150 * difficulty.scoreMultiplier).toInt()
            score += waveBonus
            player.hp = (player.hp + 25).coerceAtMost(player.maxHp)
            bannerText = "WAVE $wave CLEARED  •  +$waveBonus PTS"
            bannerTimer = 2.0f
            soundEngine?.playPickup()
        }

        if (pendingNextWave) {
            waveTransitionTimer -= dt
            if (waveTransitionTimer <= 0f) {
                pendingNextWave = false
                wave += 1
                spawnWave(wave)
            }
        }
    }

    private fun spawnWave(waveNumber: Int) {
        enemies.clear()
        lockedTargetId = null
        val count = when (waveNumber) {
            1 -> 3
            2 -> 4
            3 -> 5
            else -> (5 + (waveNumber - 3).coerceAtMost(3))
        }
        totalWaveEnemies = count

        val sortedSpawns = map.enemySpawns.sortedByDescending {
            hypot(it.x - player.x, it.y - player.y)
        }

        for (i in 0 until count) {
            val spawn = sortedSpawns[i % sortedSpawns.size]
            val jitterX = if (i >= sortedSpawns.size) (Random.nextFloat() - 0.5f) * 80f else 0f
            val jitterY = if (i >= sortedSpawns.size) (Random.nextFloat() - 0.5f) * 80f else 0f

            val archetype = pickArchetype(waveNumber, i)
            val (hp, maxSpeed, reload, radius) = when (archetype) {
                EnemyArchetype.SCOUT -> EnemySpec(46 + waveNumber * 4, 152f, 1.35f, 21f)
                EnemyArchetype.VANGUARD -> EnemySpec(72 + waveNumber * 6, 118f, 1.65f, 23f)
                EnemyArchetype.STRIKER -> EnemySpec(68 + waveNumber * 6, 134f, 1.45f, 22f)
                EnemyArchetype.JUGGERNAUT -> EnemySpec(125 + waveNumber * 12, 86f, 2.05f, 26f)
            }

            val facingPlayer = PhysicsHelpers.angleTo(spawn.x, spawn.y, player.x, player.y)
            enemies.add(
                Tank(
                    id = nextEntityId++,
                    isPlayer = false,
                    archetype = archetype,
                    x = (spawn.x + jitterX).coerceIn(60f, map.width - 60f),
                    y = (spawn.y + jitterY).coerceIn(60f, map.height - 60f),
                    radius = radius,
                    hullAngle = facingPlayer,
                    turretAngle = facingPlayer,
                    maxSpeed = maxSpeed,
                    hullTurnSpeed = if (archetype == EnemyArchetype.JUGGERNAUT) 2.2f else 3.2f,
                    turretTurnSpeed = if (archetype == EnemyArchetype.JUGGERNAUT) 2.4f else 3.8f,
                    hp = hp,
                    maxHp = hp,
                    reloadTimer = 0.8f + i * 0.25f,
                    reloadDuration = reload,
                    aiTargetX = player.x,
                    aiTargetY = player.y,
                    aiStrafeDir = if (i % 2 == 0) 1f else -1f,
                    aiFireDelay = difficulty.reactionMin + Random.nextFloat() * 0.4f,
                    aiAlerted = difficulty == AiDifficulty.EXPERT
                )
            )
        }

        bannerText = "WAVE ${waveNumber.toString().padStart(2, '0')}  •  $count HOSTILES [${difficulty.label}]"
        bannerTimer = 2.4f
    }

    private fun pickArchetype(waveNumber: Int, index: Int): EnemyArchetype {
        return when (waveNumber) {
            1 -> if (index == 0) EnemyArchetype.SCOUT else EnemyArchetype.VANGUARD
            2 -> when (index) {
                0 -> EnemyArchetype.SCOUT
                3 -> EnemyArchetype.JUGGERNAUT
                else -> EnemyArchetype.VANGUARD
            }
            3 -> when (index % 4) {
                0 -> EnemyArchetype.SCOUT
                1 -> EnemyArchetype.VANGUARD
                2 -> EnemyArchetype.STRIKER
                else -> EnemyArchetype.JUGGERNAUT
            }
            else -> when (index % 4) {
                0 -> EnemyArchetype.STRIKER
                1 -> EnemyArchetype.JUGGERNAUT
                2 -> EnemyArchetype.VANGUARD
                else -> EnemyArchetype.SCOUT
            }
        }
    }

    private fun updateObstacles(dt: Float) {
        for (i in obstacles.indices) {
            val obs = obstacles[i]
            if (obs.hitFlash > 0f) {
                obs.hitFlash = (obs.hitFlash - dt * 6f).coerceAtLeast(0f)
            }
        }
    }

    private fun updateParticlesAndLights(dt: Float) {
        val lightIt = pointLights.iterator()
        while (lightIt.hasNext()) {
            val l = lightIt.next()
            l.age += dt
            if (l.isDead) lightIt.remove()
        }

        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.age += dt
            if (p.isDead) {
                it.remove()
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            p.rotation += p.angularVel * dt

            when (p.kind) {
                ParticleKind.DEBRIS_BRICK,
                ParticleKind.DEBRIS_CONCRETE,
                ParticleKind.DEBRIS_WOOD -> {
                    p.vz -= 290f * dt
                    if (p.z < 0f) {
                        p.z = 0f
                        p.vz = -p.vz * 0.32f
                        p.vx *= 0.65f
                        p.vy *= 0.65f
                    }
                }
                ParticleKind.DEBRIS_LEAF -> {
                    p.vz -= 75f * dt
                    p.vx *= (1f - dt * 1.5f).coerceAtLeast(0f)
                    p.vy *= (1f - dt * 1.5f).coerceAtLeast(0f)
                    if (p.z < 0f) p.z = 0f
                }
                ParticleKind.SMOKE -> {
                    p.vx *= (1f - dt * 1.8f).coerceAtLeast(0f)
                    p.vy *= (1f - dt * 1.8f).coerceAtLeast(0f)
                    p.size = p.size + (p.maxSize - p.size) * dt * 2.8f
                }
                ParticleKind.EMBER -> {
                    // Lingering embers drift upward with subtle horizontal flutter
                    p.vx += sin(worldTime * 8f + p.rotation) * 14f * dt
                    p.vy += cos(worldTime * 7f + p.rotation) * 14f * dt
                    p.vx *= (1f - dt * 1.2f).coerceAtLeast(0f)
                    p.vy *= (1f - dt * 1.2f).coerceAtLeast(0f)
                }
                ParticleKind.SHOCKWAVE -> {
                    p.size = p.maxSize * p.progress
                }
                else -> {
                    p.vx *= (1f - dt * 3.5f).coerceAtLeast(0f)
                    p.vy *= (1f - dt * 3.5f).coerceAtLeast(0f)
                }
            }
        }
    }

    private fun updateTreadsAndCallouts(dt: Float) {
        val treadIt = treadMarks.iterator()
        while (treadIt.hasNext()) {
            val tm = treadIt.next()
            tm.alpha -= dt * 0.025f
            if (tm.alpha <= 0.02f) treadIt.remove()
        }

        val calloutIt = callouts.iterator()
        while (calloutIt.hasNext()) {
            val c = calloutIt.next()
            c.age += dt
            if (c.isExpired) calloutIt.remove()
        }
    }

    private fun updateCamera(dt: Float) {
        // Tighter aim lead tailored for the closer 2.25x tactical camera zoom
        val aimLeadX = cos(player.turretAngle) * 38f
        val aimLeadY = sin(player.turretAngle) * 38f
        val targetCamX = player.x + aimLeadX
        val targetCamY = player.y + aimLeadY
        val lerp = (dt * 7.5f).coerceIn(0f, 1f)
        cameraX += (targetCamX - cameraX) * lerp
        cameraY += (targetCamY - cameraY) * lerp

        if (shakeIntensity > 0.1f) {
            shakeOffsetX = (Random.nextFloat() * 2f - 1f) * shakeIntensity
            shakeOffsetY = (Random.nextFloat() * 2f - 1f) * shakeIntensity
            shakeIntensity *= (1f - dt * 10f).coerceAtLeast(0f)
        } else {
            shakeIntensity = 0f
            shakeOffsetX = 0f
            shakeOffsetY = 0f
        }
    }

    private fun addShake(amount: Float) {
        shakeIntensity = (shakeIntensity + amount).coerceAtMost(20f)
    }

    private fun addPointLight(x: Float, y: Float, maxRadius: Float, colorArgb: Long, lifetime: Float, peakAlpha: Float) {
        pointLights.add(DynamicPointLight(x, y, maxRadius, colorArgb, lifetime = lifetime, peakAlpha = peakAlpha))
        if (pointLights.size > 24) {
            pointLights.removeAt(0)
        }
    }

    private fun addDecal(kind: DecalKind, x: Float, y: Float, radius: Float, angle: Float, alpha: Float) {
        decals.add(GroundDecal(kind, x, y, radius, angle, alpha))
        if (decals.size > 180) {
            decals.removeAt(0)
        }
    }

    private fun spawnMuzzleFlash(x: Float, y: Float, angle: Float) {
        // Volumetric point-light flash on street & nearby walls
        addPointLight(x, y, 135f, 0xFFFFB240L, lifetime = 0.14f, peakAlpha = 0.62f)
        particles.add(
            Particle(
                kind = ParticleKind.MUZZLE_FLASH,
                x = x,
                y = y,
                z = 22f,
                vx = cos(angle) * 32f,
                vy = sin(angle) * 32f,
                vz = 0f,
                size = 26f,
                maxSize = 32f,
                lifetime = 0.10f,
                rotation = angle,
                colorArgb = 0xFFFFE585L
            )
        )
        repeat(6) {
            val spread = angle + (Random.nextFloat() - 0.5f) * 0.65f
            val spd = 55f + Random.nextFloat() * 95f
            particles.add(
                Particle(
                    kind = ParticleKind.SMOKE,
                    x = x,
                    y = y,
                    z = 22f,
                    vx = cos(spread) * spd,
                    vy = sin(spread) * spd,
                    vz = 16f,
                    size = 6f,
                    maxSize = 24f,
                    lifetime = 0.55f + Random.nextFloat() * 0.30f,
                    colorArgb = 0xAA3A3B3AL
                )
            )
        }
    }

    private fun spawnRicochetSparks(x: Float, y: Float, nx: Float, ny: Float) {
        addPointLight(x, y, 95f, 0xFF5CE1E6L, lifetime = 0.18f, peakAlpha = 0.55f)
        val baseAngle = atan2(ny, nx)
        particles.add(
            Particle(
                kind = ParticleKind.SHOCKWAVE,
                x = x,
                y = y,
                z = 20f,
                vx = 0f,
                vy = 0f,
                vz = 0f,
                size = 4f,
                maxSize = 36f,
                lifetime = 0.22f,
                colorArgb = 0xFF7BE8FFL
            )
        )
        repeat(18) {
            val a = baseAngle + (Random.nextFloat() - 0.5f) * 1.9f
            val spd = 140f + Random.nextFloat() * 220f
            particles.add(
                Particle(
                    kind = ParticleKind.SPARK,
                    x = x,
                    y = y,
                    z = 20f,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd,
                    vz = 40f + Random.nextFloat() * 60f,
                    size = 4.5f,
                    maxSize = 4.5f,
                    lifetime = 0.26f + Random.nextFloat() * 0.20f,
                    colorArgb = if (it % 2 == 0) 0xFFFFFFFFL else 0xFF66E0FFL
                )
            )
        }
    }

    private fun spawnImpactSparks(x: Float, y: Float, count: Int) {
        repeat(count) {
            val a = Random.nextFloat() * (PI * 2.0).toFloat()
            val spd = 85f + Random.nextFloat() * 170f
            particles.add(
                Particle(
                    kind = ParticleKind.SPARK,
                    x = x,
                    y = y,
                    z = 16f,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd,
                    vz = 30f + Random.nextFloat() * 55f,
                    size = 3.8f,
                    maxSize = 3.8f,
                    lifetime = 0.24f + Random.nextFloat() * 0.22f,
                    colorArgb = 0xFFFFB84DL
                )
            )
        }
    }

    private fun spawnObstacleHitParticles(type: ObstacleType, x: Float, y: Float, destroyed: Boolean) {
        val debrisKind = when (type) {
            ObstacleType.WOODEN_CRATE -> ParticleKind.DEBRIS_WOOD
            ObstacleType.CONCRETE_BARRICADE, ObstacleType.FOUNTAIN_MONUMENT -> ParticleKind.DEBRIS_CONCRETE
            ObstacleType.TREE -> ParticleKind.DEBRIS_LEAF
            else -> ParticleKind.DEBRIS_BRICK
        }
        val color = when (type) {
            ObstacleType.WOODEN_CRATE -> 0xFF6B4E31L
            ObstacleType.CONCRETE_BARRICADE, ObstacleType.FOUNTAIN_MONUMENT -> 0xFF636866L
            ObstacleType.TREE -> 0xFF2F4A31L
            else -> 0xFF6E3529L
        }
        val count = if (destroyed) 20 else 8
        repeat(count) {
            val a = Random.nextFloat() * (PI * 2.0).toFloat()
            val spd = (if (destroyed) 90f else 55f) + Random.nextFloat() * 140f
            particles.add(
                Particle(
                    kind = debrisKind,
                    x = x,
                    y = y,
                    z = 14f + Random.nextFloat() * 20f,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd,
                    vz = 85f + Random.nextFloat() * 130f,
                    size = if (destroyed) 5.5f + Random.nextFloat() * 4.5f else 3.5f + Random.nextFloat() * 2.5f,
                    maxSize = 9f,
                    lifetime = 0.6f + Random.nextFloat() * 0.5f,
                    rotation = Random.nextFloat() * 6.28f,
                    angularVel = (Random.nextFloat() - 0.5f) * 14f,
                    colorArgb = color
                )
            )
        }
    }

    private fun spawnExplosion(x: Float, y: Float, scale: Float) {
        // Intense warm point-light illumination radiating over nearby buildings & wet asphalt
        addPointLight(x, y, 165f * scale, 0xFFFF7A1FL, lifetime = 0.42f * scale.coerceAtLeast(0.8f), peakAlpha = 0.72f)

        particles.add(
            Particle(
                kind = ParticleKind.SHOCKWAVE,
                x = x,
                y = y,
                z = 16f,
                vx = 0f,
                vy = 0f,
                vz = 0f,
                size = 8f,
                maxSize = 72f * scale,
                lifetime = 0.34f,
                colorArgb = 0xFFFFA940L
            )
        )
        repeat((9 * scale).toInt().coerceAtLeast(5)) {
            val a = Random.nextFloat() * (PI * 2.0).toFloat()
            val spd = Random.nextFloat() * 88f * scale
            particles.add(
                Particle(
                    kind = ParticleKind.FIREBALL,
                    x = x + (Random.nextFloat() - 0.5f) * 10f,
                    y = y + (Random.nextFloat() - 0.5f) * 10f,
                    z = 18f,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd,
                    vz = 22f + Random.nextFloat() * 30f,
                    size = (12f + Random.nextFloat() * 13f) * scale,
                    maxSize = 26f * scale,
                    lifetime = 0.24f + Random.nextFloat() * 0.20f,
                    colorArgb = if (it % 2 == 0) 0xFFFFE699L else 0xFFFF5A14L
                )
            )
        }
        // Thick dark gritty smoke plumes rising into the air
        repeat((12 * scale).toInt().coerceAtLeast(7)) {
            val a = Random.nextFloat() * (PI * 2.0).toFloat()
            val spd = 18f + Random.nextFloat() * 62f * scale
            particles.add(
                Particle(
                    kind = ParticleKind.SMOKE,
                    x = x + (Random.nextFloat() - 0.5f) * 14f,
                    y = y + (Random.nextFloat() - 0.5f) * 14f,
                    z = 22f + Random.nextFloat() * 10f,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd,
                    vz = 26f + Random.nextFloat() * 28f,
                    size = 11f * scale,
                    maxSize = (32f + Random.nextFloat() * 18f) * scale,
                    lifetime = 1.05f + Random.nextFloat() * 0.75f,
                    colorArgb = if (it % 3 == 0) 0xDD151617L else 0xCC242627L
                )
            )
        }
        // Lingering glowing ember sparks floating slowly out of the blast
        repeat((14 * scale).toInt().coerceAtLeast(8)) {
            val a = Random.nextFloat() * (PI * 2.0).toFloat()
            val spd = 24f + Random.nextFloat() * 95f * scale
            particles.add(
                Particle(
                    kind = ParticleKind.EMBER,
                    x = x,
                    y = y,
                    z = 18f + Random.nextFloat() * 14f,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd,
                    vz = 24f + Random.nextFloat() * 44f,
                    size = 2.4f + Random.nextFloat() * 2.2f,
                    maxSize = 4f,
                    lifetime = 1.15f + Random.nextFloat() * 1.1f,
                    rotation = Random.nextFloat() * 6.28f,
                    colorArgb = if (it % 2 == 0) 0xFFFFA02BL else 0xFFFF551AL
                )
            )
        }
        spawnImpactSparks(x, y, (14 * scale).toInt().coerceAtLeast(8))
    }

    private fun segmentHitsCircle(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        cx: Float,
        cy: Float,
        radius: Float
    ): Boolean {
        val dx = x1 - x0
        val dy = y1 - y0
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq < 1e-6f) 0f else (((cx - x0) * dx + (cy - y0) * dy) / lenSq).coerceIn(0f, 1f)
        val px = x0 + t * dx
        val py = y0 + t * dy
        val distSq = (cx - px) * (cx - px) + (cy - py) * (cy - py)
        return distSq <= radius * radius
    }

    private data class EnemySpec(
        val hp: Int,
        val speed: Float,
        val reload: Float,
        val radius: Float
    )
}
