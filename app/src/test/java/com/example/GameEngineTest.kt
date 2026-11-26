package com.example

import com.example.game.engine.GameEngine
import com.example.game.engine.PhysicsHelpers
import com.example.game.model.AiDifficulty
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {

    @Test
    fun initialWaveSpawnsThreeEnemiesAndValidMap() {
        val engine = GameEngine(soundEngine = null, difficulty = AiDifficulty.MEDIUM)
        assertEquals(1, engine.wave)
        assertEquals(3, engine.enemies.size)
        assertEquals(10, engine.player.ammoInMag)
        assertEquals(10, engine.player.magazineCapacity)
        assertTrue(engine.player.isAlive)
        assertTrue(engine.obstacles.any { it.type == ObstacleType.BRICK_BUILDING && it.blocksLineOfSight })
        assertTrue(engine.obstacles.any { it.type == ObstacleType.STEEL_BARRIER && it.ricochetSurface })
    }

    @Test
    fun rapidFireEmptiesTenRoundMagazineAndTriggersTwoSecondReload() {
        val engine = GameEngine(soundEngine = null)
        engine.enemies.clear()

        // Fire all 10 rounds spaced by 0.16s rapid cadence
        repeat(10) { shot ->
            engine.requestFireOnce()
            assertEquals(9 - shot, engine.player.ammoInMag)
            if (shot < 9) {
                repeat(11) { engine.step(0.016f) } // ~0.176s > 0.15s cooldown
            }
        }

        // Empty magazine triggers 2.0s auto-reload
        assertEquals(0, engine.player.ammoInMag)
        assertTrue(engine.player.isReloadingMag)

        // Cannot fire while reloading
        val shellCountDuringReload = engine.shells.size
        engine.requestFireOnce()
        assertEquals(shellCountDuringReload, engine.shells.size)

        // Advance slightly over 2.0 seconds -> magazine refills to 10/10
        repeat(130) { engine.step(0.016f) }
        assertFalse(engine.player.isReloadingMag)
        assertEquals(10, engine.player.ammoInMag)
    }

    @Test
    fun targetLockSnapsToClosestLosEnemyAndClearsOnManualTurretInput() {
        val engine = GameEngine(soundEngine = null)
        val enemy = engine.enemies.first()
        // Place enemy clearly in direct LOS east of player
        enemy.x = engine.player.x + 140f
        enemy.y = engine.player.y
        engine.player.turretAngle = Math.PI.toFloat() // Facing opposite direction

        val locked = engine.activateTargetLock()
        assertTrue(locked)
        assertEquals(enemy.id, engine.lockedTargetId)
        assertEquals(0f, engine.player.turretAngle, 0.05f)

        // Moving right turret joystick manually overrides the lock
        engine.aimInputX = 0f
        engine.aimInputY = 1f
        engine.step(0.016f)
        assertNull(engine.lockedTargetId)
    }

    @Test
    fun destructibleCrateCrumblesOnShellImpact() {
        val engine = GameEngine(soundEngine = null)
        val crate = engine.obstacles.first { it.type == ObstacleType.WOODEN_CRATE }
        engine.player.x = crate.centerX
        engine.player.y = crate.y + crate.height + 65f
        engine.player.turretAngle = (-Math.PI / 2.0).toFloat()
        engine.enemies.clear()

        // Rapid fire 2 shots (22 dmg each vs 25 HP crate)
        engine.requestFireOnce()
        repeat(11) { engine.step(0.016f) }
        engine.requestFireOnce()
        repeat(20) { engine.step(0.016f) }

        assertTrue(crate.isDestroyed)
        assertTrue(engine.decals.isNotEmpty())
        assertFalse(engine.score == 0)
    }

    @Test
    fun shellRicochetsOnceOffSteelBarrierInEngine() {
        val engine = GameEngine(soundEngine = null)
        val steel = engine.obstacles.first { it.type == ObstacleType.STEEL_BARRIER }
        engine.enemies.clear()
        engine.player.x = steel.x - 75f
        engine.player.y = steel.centerY
        engine.player.turretAngle = 0f

        engine.requestFireOnce()
        var bounced = false
        repeat(25) {
            engine.step(0.016f)
            if (engine.shells.any { it.bouncedOnce && it.vx < 0f }) {
                bounced = true
            }
        }
        assertTrue("Expected shell to ricochet off steel barrier", bounced)
        assertFalse(steel.isDestroyed)
    }

    @Test
    fun difficultyTiersScaleAiParametersMonotonically() {
        assertTrue(AiDifficulty.EASY.speedScale < AiDifficulty.MEDIUM.speedScale)
        assertTrue(AiDifficulty.MEDIUM.speedScale < AiDifficulty.HARD.speedScale)
        assertTrue(AiDifficulty.HARD.speedScale < AiDifficulty.EXPERT.speedScale)

        assertTrue(AiDifficulty.EASY.aimSpreadRad > AiDifficulty.MEDIUM.aimSpreadRad)
        assertTrue(AiDifficulty.MEDIUM.aimSpreadRad > AiDifficulty.HARD.aimSpreadRad)
        assertTrue(AiDifficulty.HARD.aimSpreadRad > AiDifficulty.EXPERT.aimSpreadRad)

        assertTrue(AiDifficulty.EASY.detectionRange < AiDifficulty.EXPERT.detectionRange)
    }

    @Test
    fun steelRaycastComputesExactNormal() {
        val steel = Obstacle(
            id = 999,
            type = ObstacleType.STEEL_BARRIER,
            x = 200f,
            y = 100f,
            width = 24f,
            height = 120f,
            elevation = 38f,
            hp = 9999,
            maxHp = 9999,
            destructible = false,
            ricochetSurface = true
        )
        val hit = PhysicsHelpers.raycastSegmentObstacle(150f, 160f, 230f, 160f, 5f, steel)
        assertNotNull(hit)
        assertEquals(-1f, hit!!.normalX, 0.001f)
        assertEquals(0f, hit.normalY, 0.001f)
    }
}
