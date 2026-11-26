package com.example.game.map

import com.example.R
import com.example.game.model.ArenaMapData
import com.example.game.model.CombatSector
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleType
import com.example.game.model.RoadRect
import com.example.game.model.Vec2

object CombatCatalog {
    const val MAP_ABANDONED_TOWN = "abandoned_town"
    const val MAP_WINTER_STORM = "winter_storm"
    const val MAP_SCORCHED_DESERT = "scorched_desert"
    const val MAP_IRONWOOD_FOREST = "ironwood_forest"

    val sectors: List<CombatSector> = listOf(
        CombatSector(
            id = MAP_ABANDONED_TOWN,
            nameRes = R.string.map_town_name,
            descRes = R.string.map_town_desc,
            previewRes = R.drawable.img_map_abandoned_town_1795708441439,
            unlocked = true,
            threatRating = "MODERATE",
            terrainTag = "URBAN RUINS",
            arenaSizeLabel = "1800 × 1200"
        ),
        CombatSector(
            id = MAP_WINTER_STORM,
            nameRes = R.string.map_winter_name,
            descRes = R.string.map_winter_desc,
            previewRes = R.drawable.img_map_winter_storm_1795708442695,
            unlocked = false,
            threatRating = "HIGH",
            terrainTag = "BLIZZARD",
            arenaSizeLabel = "2000 × 1300"
        ),
        CombatSector(
            id = MAP_SCORCHED_DESERT,
            nameRes = R.string.map_desert_name,
            descRes = R.string.map_desert_desc,
            previewRes = R.drawable.img_map_desert_canyon_1795708442867,
            unlocked = false,
            threatRating = "SEVERE",
            terrainTag = "ARID CANYON",
            arenaSizeLabel = "2200 × 1400"
        ),
        CombatSector(
            id = MAP_IRONWOOD_FOREST,
            nameRes = R.string.map_forest_name,
            descRes = R.string.map_forest_desc,
            previewRes = R.drawable.img_map_ironwood_forest_1795708442923,
            unlocked = false,
            threatRating = "EXTREME",
            terrainTag = "WOODLAND",
            arenaSizeLabel = "2000 × 1400"
        )
    )

    fun buildAbandonedTown(): ArenaMapData {
        val width = 1800f
        val height = 1200f
        var nextId = 1

        fun addObstacle(
            list: MutableList<Obstacle>,
            type: ObstacleType,
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            roofStyle: Int = 0
        ) {
            val (elevation, hp, destructible, ricochet) = when (type) {
                ObstacleType.BRICK_BUILDING -> Quad(88f, 150, true, false)
                ObstacleType.BRICK_WALL -> Quad(44f, 75, true, false)
                ObstacleType.CONCRETE_BARRICADE -> Quad(26f, 50, true, false)
                ObstacleType.WOODEN_CRATE -> Quad(22f, 25, true, false)
                ObstacleType.STEEL_BARRIER -> Quad(38f, 9999, false, true)
                ObstacleType.TREE -> Quad(74f, 35, true, false)
                ObstacleType.FOUNTAIN_MONUMENT -> Quad(52f, 180, true, false)
            }
            list += Obstacle(
                id = nextId++,
                type = type,
                x = x,
                y = y,
                width = w,
                height = h,
                elevation = elevation,
                hp = hp,
                maxHp = hp,
                destructible = destructible,
                ricochetSurface = ricochet,
                roofStyle = roofStyle
            )
        }

        val roads = listOf(
            // Central East-West Avenue
            RoadRect(0f, 510f, width, 180f, horizontal = true),
            // Central North-South Avenue
            RoadRect(810f, 0f, 180f, height, horizontal = false),
            // North & South Ring Boulevards
            RoadRect(120f, 110f, width - 240f, 115f, horizontal = true),
            RoadRect(120f, height - 225f, width - 240f, 115f, horizontal = true),
            // West & East Ring Boulevards
            RoadRect(120f, 110f, 115f, height - 220f, horizontal = false),
            RoadRect(width - 235f, 110f, 115f, height - 220f, horizontal = false)
        )

        val plaza = RoadRect(730f, 430f, 340f, 340f, horizontal = true)
        val obstacles = mutableListOf<Obstacle>()

        // === CENTRAL TOWN SQUARE ===
        addObstacle(obstacles, ObstacleType.FOUNTAIN_MONUMENT, 862f, 562f, 76f, 76f, roofStyle = 0)

        // Four Reinforced Steel Ricochet Barriers framing central approach lanes
        addObstacle(obstacles, ObstacleType.STEEL_BARRIER, 660f, 445f, 24f, 96f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.STEEL_BARRIER, 1116f, 659f, 24f, 96f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.STEEL_BARRIER, 965f, 375f, 96f, 24f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.STEEL_BARRIER, 739f, 801f, 96f, 24f, roofStyle = 1)

        // Additional outer Steel Ricochet Plates on flank corridors
        addObstacle(obstacles, ObstacleType.STEEL_BARRIER, 465f, 588f, 90f, 24f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.STEEL_BARRIER, 1245f, 588f, 90f, 24f, roofStyle = 1)

        // === NORTH-WEST CITY BLOCK (Brick Buildings + Courtyard Walls) ===
        addObstacle(obstacles, ObstacleType.BRICK_BUILDING, 305f, 280f, 155f, 120f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.BRICK_BUILDING, 535f, 265f, 115f, 125f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.BRICK_WALL, 460f, 330f, 75f, 22f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 480f, 365f, 34f, 34f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 518f, 365f, 34f, 34f, roofStyle = 1)

        // === NORTH-EAST CITY BLOCK ===
        addObstacle(obstacles, ObstacleType.BRICK_BUILDING, 1145f, 265f, 125f, 120f, roofStyle = 2)
        addObstacle(obstacles, ObstacleType.BRICK_BUILDING, 1345f, 285f, 145f, 115f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.BRICK_WALL, 1270f, 325f, 75f, 22f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 1145f, 405f, 34f, 34f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 1184f, 405f, 34f, 34f, roofStyle = 0)

        // === SOUTH-WEST CITY BLOCK ===
        addObstacle(obstacles, ObstacleType.BRICK_BUILDING, 305f, 780f, 145f, 125f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.BRICK_BUILDING, 530f, 795f, 120f, 115f, roofStyle = 2)
        addObstacle(obstacles, ObstacleType.BRICK_WALL, 450f, 845f, 80f, 22f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 325f, 730f, 34f, 34f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 364f, 730f, 34f, 34f, roofStyle = 1)

        // === SOUTH-EAST CITY BLOCK ===
        addObstacle(obstacles, ObstacleType.BRICK_BUILDING, 1150f, 790f, 120f, 120f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.BRICK_BUILDING, 1340f, 780f, 155f, 125f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.BRICK_WALL, 1270f, 840f, 70f, 22f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 1390f, 732f, 34f, 34f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 1429f, 732f, 34f, 34f, roofStyle = 0)

        // === CONCRETE ROAD BARRICADES (Tactical Urban Cover) ===
        addObstacle(obstacles, ObstacleType.CONCRETE_BARRICADE, 600f, 520f, 22f, 68f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.CONCRETE_BARRICADE, 1178f, 612f, 22f, 68f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.CONCRETE_BARRICADE, 822f, 330f, 68f, 22f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.CONCRETE_BARRICADE, 910f, 850f, 68f, 22f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.CONCRETE_BARRICADE, 335f, 470f, 74f, 22f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.CONCRETE_BARRICADE, 1390f, 708f, 74f, 22f, roofStyle = 1)

        // === EXTRA SUPPLY CRATES ON SIDE STREETS ===
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 830f, 135f, 34f, 34f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 936f, 1030f, 34f, 34f, roofStyle = 1)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 245f, 520f, 34f, 34f, roofStyle = 0)
        addObstacle(obstacles, ObstacleType.WOODEN_CRATE, 1520f, 646f, 34f, 34f, roofStyle = 1)

        // === URBAN PARK TREES (2.5D Layered Swaying Foliage) ===
        val treeCoords = listOf(
            Vec2(54f, 54f), Vec2(1690f, 54f),
            Vec2(54f, 1090f), Vec2(1690f, 1090f),
            Vec2(48f, 440f), Vec2(48f, 710f),
            Vec2(1696f, 440f), Vec2(1696f, 710f),
            Vec2(665f, 48f), Vec2(1080f, 48f),
            Vec2(665f, 1096f), Vec2(1080f, 1096f)
        )
        treeCoords.forEachIndexed { idx, pos ->
            addObstacle(obstacles, ObstacleType.TREE, pos.x, pos.y, 56f, 56f, roofStyle = idx % 3)
        }

        // Player spawns in the West-Central road clear lane facing East
        val playerSpawn = Vec2(280f, 600f)

        // Well-spaced enemy spawn zones across North, East, South, and corners
        val enemySpawns = listOf(
            Vec2(1585f, 600f),
            Vec2(900f, 165f),
            Vec2(900f, 1030f),
            Vec2(1595f, 170f),
            Vec2(1595f, 1025f),
            Vec2(180f, 170f),
            Vec2(180f, 1025f),
            Vec2(1310f, 165f),
            Vec2(1310f, 1030f)
        )

        return ArenaMapData(
            id = MAP_ABANDONED_TOWN,
            width = width,
            height = height,
            roads = roads,
            plazaRect = plaza,
            obstacles = obstacles,
            playerSpawn = playerSpawn,
            enemySpawns = enemySpawns
        )
    }

    private data class Quad(
        val elevation: Float,
        val hp: Int,
        val destructible: Boolean,
        val ricochet: Boolean
    )
}
