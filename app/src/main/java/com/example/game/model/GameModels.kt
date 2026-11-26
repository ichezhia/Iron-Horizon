package com.example.game.model

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import kotlin.math.hypot

@Immutable
data class Vec2(val x: Float = 0f, val y: Float = 0f) {
    operator fun plus(other: Vec2) = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2) = Vec2(x - other.x, y - other.y)
    operator fun times(scalar: Float) = Vec2(x * scalar, y * scalar)
    fun length(): Float = hypot(x, y)
    fun normalized(): Vec2 {
        val len = length()
        return if (len > 0.0001f) Vec2(x / len, y / len) else Vec2(0f, 0f)
    }
    fun dot(other: Vec2): Float = x * other.x + y * other.y
}

enum class AiDifficulty(
    val label: String,
    val speedScale: Float,
    val turretTurnScale: Float,
    val aimSpreadRad: Float,
    val reloadScale: Float,
    val reactionMin: Float,
    val reactionMax: Float,
    val detectionRange: Float,
    val leadFactor: Float,
    val flankChance: Float,
    val scoreMultiplier: Float
) {
    EASY(
        label = "EASY",
        speedScale = 0.56f,
        turretTurnScale = 0.42f,
        aimSpreadRad = 0.30f,
        reloadScale = 1.65f,
        reactionMin = 0.85f,
        reactionMax = 1.35f,
        detectionRange = 410f,
        leadFactor = 0.0f,
        flankChance = 0.12f,
        scoreMultiplier = 0.85f
    ),
    MEDIUM(
        label = "MEDIUM",
        speedScale = 0.78f,
        turretTurnScale = 0.68f,
        aimSpreadRad = 0.16f,
        reloadScale = 1.25f,
        reactionMin = 0.45f,
        reactionMax = 0.82f,
        detectionRange = 540f,
        leadFactor = 0.14f,
        flankChance = 0.32f,
        scoreMultiplier = 1.0f
    ),
    HARD(
        label = "HARD",
        speedScale = 0.96f,
        turretTurnScale = 0.96f,
        aimSpreadRad = 0.075f,
        reloadScale = 0.98f,
        reactionMin = 0.22f,
        reactionMax = 0.42f,
        detectionRange = 680f,
        leadFactor = 0.34f,
        flankChance = 0.58f,
        scoreMultiplier = 1.25f
    ),
    EXPERT(
        label = "EXPERT",
        speedScale = 1.12f,
        turretTurnScale = 1.28f,
        aimSpreadRad = 0.025f,
        reloadScale = 0.82f,
        reactionMin = 0.08f,
        reactionMax = 0.18f,
        detectionRange = 840f,
        leadFactor = 0.68f,
        flankChance = 0.78f,
        scoreMultiplier = 1.5f
    );

    companion object {
        fun fromName(name: String?): AiDifficulty =
            entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

enum class ObstacleType {
    BRICK_BUILDING,      // Tall urban brick structure, casts full LOS shadow, destructible
    BRICK_WALL,          // Mid-height masonry wall, casts LOS shadow, destructible
    CONCRETE_BARRICADE,  // Road Jersey barrier, destructible
    WOODEN_CRATE,        // Supply crate, 1-hit shatter, can drop repair/boost
    STEEL_BARRIER,       // Reinforced rusty steel plate, casts LOS shadow, ricochets shells once
    TREE,                // Swaying 2.5D canopy tree, destructible timber/foliage
    FOUNTAIN_MONUMENT    // Central town square stone monument, casts LOS shadow, heavily armored
}

data class Obstacle(
    val id: Int,
    val type: ObstacleType,
    var x: Float,          // Top-left world X
    var y: Float,          // Top-left world Y
    val width: Float,
    val height: Float,
    val elevation: Float,  // 2.5D height in world units
    var hp: Int,
    val maxHp: Int,
    val destructible: Boolean,
    val ricochetSurface: Boolean = false,
    val roofStyle: Int = 0, // Visual variation for buildings/crates
    var hitFlash: Float = 0f
) {
    val centerX: Float get() = x + width * 0.5f
    val centerY: Float get() = y + height * 0.5f
    val isDestroyed: Boolean get() = destructible && hp <= 0
    val damageRatio: Float get() = if (maxHp > 0) 1f - (hp.coerceAtLeast(0).toFloat() / maxHp) else 0f
    val blocksLineOfSight: Boolean
        get() = !isDestroyed && (
            type == ObstacleType.BRICK_BUILDING ||
                type == ObstacleType.BRICK_WALL ||
                type == ObstacleType.STEEL_BARRIER ||
                type == ObstacleType.FOUNTAIN_MONUMENT
            )
}

enum class EnemyArchetype {
    SCOUT,       // Fast, agile, lighter armor
    VANGUARD,    // Balanced main battle tank
    JUGGERNAUT,  // Heavy armor, slower, high damage cannon
    STRIKER      // Tactical flanker, faster shells
}

data class Tank(
    val id: Int,
    val isPlayer: Boolean,
    val archetype: EnemyArchetype = EnemyArchetype.VANGUARD,
    var x: Float,
    var y: Float,
    val radius: Float,
    var hullAngle: Float,      // Radians
    var turretAngle: Float,    // Radians
    var speed: Float = 0f,
    val maxSpeed: Float,
    val hullTurnSpeed: Float,
    val turretTurnSpeed: Float,
    var hp: Int,
    val maxHp: Int,
    var reloadTimer: Float = 0f,       // Short shot-to-shot cooldown (0.15s for player)
    val reloadDuration: Float,
    val magazineCapacity: Int = 10,
    var ammoInMag: Int = 10,
    var magReloadTimer: Float = 0f,    // 2.0s full magazine reload timer
    val magReloadDuration: Float = 2.0f,
    var recoilOffset: Float = 0f,
    var treadPhase: Float = 0f,
    var hitFlash: Float = 0f,
    var treadEmitAccum: Float = 0f,
    var overchargeTimer: Float = 0f,
    var lastFiredWorldTime: Float = -10f,
    // AI fields
    var aiTargetX: Float = 0f,
    var aiTargetY: Float = 0f,
    var aiRepathTimer: Float = 0f,
    var aiStrafeDir: Float = 1f,
    var aiFireDelay: Float = 0.6f,
    var aiAlerted: Boolean = false
) {
    val isAlive: Boolean get() = hp > 0
    val isReloadingMag: Boolean get() = magReloadTimer > 0f
    val magReloadProgress: Float
        get() = if (magReloadTimer > 0f && magReloadDuration > 0f) {
            (1f - (magReloadTimer / magReloadDuration)).coerceIn(0f, 1f)
        } else {
            1f
        }
    val reloadProgress: Float
        get() = if (isReloadingMag) {
            magReloadProgress
        } else if (reloadDuration <= 0f) {
            1f
        } else {
            (1f - (reloadTimer / reloadDuration).coerceIn(0f, 1f))
        }
}

data class Shell(
    val id: Int,
    val ownerId: Int,
    val fromPlayer: Boolean,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val damage: Int,
    val radius: Float = 5.0f,
    var bouncesRemaining: Int = 1,
    var bouncedOnce: Boolean = false,
    var lifeRemaining: Float = 2.4f,
    val trail: ArrayDeque<Vec2> = ArrayDeque(14)
)

enum class ParticleKind {
    FIREBALL,
    SMOKE,
    SPARK,
    EMBER,
    DEBRIS_BRICK,
    DEBRIS_CONCRETE,
    DEBRIS_WOOD,
    DEBRIS_LEAF,
    SHOCKWAVE,
    MUZZLE_FLASH
}

data class Particle(
    val kind: ParticleKind,
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var size: Float,
    val maxSize: Float,
    var age: Float = 0f,
    val lifetime: Float,
    var rotation: Float = 0f,
    val angularVel: Float = 0f,
    val colorArgb: Long = 0xFFFFAA33L
) {
    val progress: Float get() = (age / lifetime).coerceIn(0f, 1f)
    val isDead: Boolean get() = age >= lifetime
}

/**
 * Dynamic transient point light (explosion flash, muzzle blast, burning ember glow)
 * for simulated ray-traced local illumination on pavement, tanks, and walls.
 */
data class DynamicPointLight(
    val x: Float,
    val y: Float,
    val maxRadius: Float,
    val colorArgb: Long,
    var age: Float = 0f,
    val lifetime: Float = 0.25f,
    val peakAlpha: Float = 0.65f
) {
    val isDead: Boolean get() = age >= lifetime
    val progress: Float get() = (age / lifetime).coerceIn(0f, 1f)
}

enum class DecalKind {
    SCORCH,
    RUBBLE_BRICK,
    RUBBLE_CONCRETE,
    RUBBLE_WOOD,
    TANK_WRECK
}

data class GroundDecal(
    val kind: DecalKind,
    val x: Float,
    val y: Float,
    val radius: Float,
    val angle: Float,
    val alpha: Float = 1f
)

data class TreadMark(
    val x: Float,
    val y: Float,
    val angle: Float,
    val trackHalfSpan: Float,
    var alpha: Float = 0.36f
)

enum class PickupType {
    REPAIR_KIT,
    OVERCHARGE
}

data class Pickup(
    val id: Int,
    val type: PickupType,
    val x: Float,
    val y: Float,
    var age: Float = 0f,
    val lifetime: Float = 16f
) {
    val isExpired: Boolean get() = age >= lifetime
}

data class FloatingCallout(
    val text: String,
    val x: Float,
    val y: Float,
    val colorArgb: Long,
    var age: Float = 0f,
    val lifetime: Float = 1.15f
) {
    val isExpired: Boolean get() = age >= lifetime
}

data class RoadRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val horizontal: Boolean
)

data class ArenaMapData(
    val id: String,
    val width: Float,
    val height: Float,
    val roads: List<RoadRect>,
    val plazaRect: RoadRect,
    val obstacles: List<Obstacle>,
    val playerSpawn: Vec2,
    val enemySpawns: List<Vec2>
)

@Immutable
data class CombatSector(
    val id: String,
    val nameRes: Int,
    val descRes: Int,
    @DrawableRes val previewRes: Int,
    val unlocked: Boolean,
    val threatRating: String,
    val terrainTag: String,
    val arenaSizeLabel: String
)

@Immutable
data class HudUiState(
    val playerHp: Int = 100,
    val playerMaxHp: Int = 100,
    val ammoInMag: Int = 10,
    val magazineCapacity: Int = 10,
    val isReloadingMag: Boolean = false,
    val magReloadProgress: Float = 1f,
    val shotCooldownProgress: Float = 1f,
    val hasTargetLock: Boolean = false,
    val overchargeActive: Boolean = false,
    val difficulty: AiDifficulty = AiDifficulty.MEDIUM,
    val wave: Int = 1,
    val enemiesRemaining: Int = 3,
    val totalWaveEnemies: Int = 3,
    val score: Int = 0,
    val elapsedSeconds: Int = 0,
    val isPaused: Boolean = false,
    val isGameOver: Boolean = false,
    val waveBannerText: String? = null,
    val tiltEnabled: Boolean = true,
    val audioEnabled: Boolean = true,
    val killsTotal: Int = 0,
    val ricochetKills: Int = 0
)
