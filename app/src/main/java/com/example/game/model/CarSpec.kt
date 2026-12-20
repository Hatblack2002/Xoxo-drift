package com.example.game.model

data class CarStats(
    val speed: Float,      // 0..1 normalized rating
    val accel: Float,      // 0..1 normalized rating
    val handling: Float,   // 0..1 normalized rating
    val drift: Float       // 0..1 normalized rating
)

data class CarUpgrades(
    val speedLevel: Int = 0,
    val accelLevel: Int = 0,
    val handlingLevel: Int = 0,
    val driftLevel: Int = 0
) {
    companion object {
        const val MAX_LEVEL = 5
        fun upgradeCost(currentLevel: Int): Int = when (currentLevel) {
            0 -> 150
            1 -> 280
            2 -> 450
            3 -> 700
            4 -> 1050
            else -> 0
        }
    }
}

enum class UpgradeStat(val label: String) {
    SPEED("VELOCIDAD"),
    ACCEL("ACELERACIÓN"),
    HANDLING("MANEJO"),
    DRIFT("DRIFT")
}

data class CarSpec(
    val id: String,
    val name: String,
    val category: String,
    val glbAssetPath: String,
    val price: Int,
    val accentColorHex: Long,
    val modelScale: Float,
    val baseStats: CarStats,
    val description: String,
    /** Linear RGBA PBR clearcoat paint finish applied live in Filament */
    val paintPrimaryRgba: FloatArray,
    val paintSecondaryRgba: FloatArray,
    val caliperRgba: FloatArray,
    val rimRgba: FloatArray
) {
    fun effectiveStats(upgrades: CarUpgrades): CarStats {
        fun boost(base: Float, level: Int): Float = (base + level * 0.06f).coerceIn(0f, 1f)
        return CarStats(
            speed = boost(baseStats.speed, upgrades.speedLevel),
            accel = boost(baseStats.accel, upgrades.accelLevel),
            handling = boost(baseStats.handling, upgrades.handlingLevel),
            drift = boost(baseStats.drift, upgrades.driftLevel)
        )
    }

    fun maxSpeedMps(upgrades: CarUpgrades): Float =
        30f + effectiveStats(upgrades).speed * 24f

    fun accelMps2(upgrades: CarUpgrades): Float =
        18f + effectiveStats(upgrades).accel * 16f

    fun steerRateRad(upgrades: CarUpgrades): Float =
        1.8f + effectiveStats(upgrades).handling * 1.15f

    fun driftGripFactor(upgrades: CarUpgrades): Float =
        0.55f + effectiveStats(upgrades).drift * 0.35f
}

object CarCatalog {
    const val SUPERCAR_GLB = "nfs/cars/supercar_nfs_lod0.glb"
    const val SUPERCAR_LOD1_GLB = "nfs/cars/supercar_nfs_lod1.glb"
    const val SUPERCAR_LOD2_GLB = "nfs/cars/supercar_nfs_lod2.glb"

    val REQUIRED_CAR_NODES = listOf(
        "BodyUnderside",
        "BodyDoorLColor1",
        "BodyDoorRColor1",
        "BodyHood",
        "WheelFrontL",
        "WheelFrontR",
        "WheelRearL",
        "WheelRearR"
    )

    val cars: List<CarSpec> = listOf(
        CarSpec(
            id = "xoxo_carmine",
            name = "XOXO Carmine",
            category = "STREET",
            glbAssetPath = SUPERCAR_GLB,
            price = 0,
            accentColorHex = 0xFFFF3B5C,
            modelScale = 1.0f,
            baseStats = CarStats(speed = 0.50f, accel = 0.52f, handling = 0.56f, drift = 0.54f),
            description = "Pintura metálica carmín con capa transparente (clearcoat) y pinzas rojas.",
            paintPrimaryRgba = floatArrayOf(0.58f, 0.02f, 0.06f, 1f),
            paintSecondaryRgba = floatArrayOf(0.04f, 0.04f, 0.05f, 1f),
            caliperRgba = floatArrayOf(0.85f, 0.08f, 0.12f, 1f),
            rimRgba = floatArrayOf(0.16f, 0.17f, 0.20f, 1f)
        ),
        CarSpec(
            id = "midnight_cobalt",
            name = "Midnight Cobalt",
            category = "SPORT",
            glbAssetPath = SUPERCAR_GLB,
            price = 450,
            accentColorHex = 0xFF00E5FF,
            modelScale = 1.0f,
            baseStats = CarStats(speed = 0.58f, accel = 0.60f, handling = 0.64f, drift = 0.62f),
            description = "Azul zafiro eléctrico optimizado para curvas rápidas bajo lluvia nocturna.",
            paintPrimaryRgba = floatArrayOf(0.01f, 0.16f, 0.68f, 1f),
            paintSecondaryRgba = floatArrayOf(0.02f, 0.04f, 0.08f, 1f),
            caliperRgba = floatArrayOf(0.0f, 0.85f, 1.0f, 1f),
            rimRgba = floatArrayOf(0.65f, 0.70f, 0.78f, 1f)
        ),
        CarSpec(
            id = "emerald_phantom",
            name = "Emerald Phantom",
            category = "DRIFT",
            glbAssetPath = SUPERCAR_GLB,
            price = 900,
            accentColorHex = 0xFF2CE69B,
            modelScale = 1.0f,
            baseStats = CarStats(speed = 0.64f, accel = 0.62f, handling = 0.60f, drift = 0.76f),
            description = "Verde esmeralda metálico ajustado para derrapes largos con alto control.",
            paintPrimaryRgba = floatArrayOf(0.01f, 0.42f, 0.22f, 1f),
            paintSecondaryRgba = floatArrayOf(0.03f, 0.05f, 0.04f, 1f),
            caliperRgba = floatArrayOf(0.95f, 0.72f, 0.10f, 1f),
            rimRgba = floatArrayOf(0.45f, 0.36f, 0.20f, 1f)
        ),
        CarSpec(
            id = "solar_velocity",
            name = "Solar Velocity",
            category = "TRACK",
            glbAssetPath = SUPERCAR_GLB,
            price = 1600,
            accentColorHex = 0xFFFFC847,
            modelScale = 1.0f,
            baseStats = CarStats(speed = 0.72f, accel = 0.72f, handling = 0.74f, drift = 0.68f),
            description = "Acabado oro líquido de competición con telemetría agresiva de circuito.",
            paintPrimaryRgba = floatArrayOf(0.85f, 0.46f, 0.02f, 1f),
            paintSecondaryRgba = floatArrayOf(0.04f, 0.04f, 0.04f, 1f),
            caliperRgba = floatArrayOf(1.0f, 0.22f, 0.12f, 1f),
            rimRgba = floatArrayOf(0.10f, 0.11f, 0.13f, 1f)
        ),
        CarSpec(
            id = "obsidian_carbon",
            name = "Obsidian Carbon",
            category = "HYPER",
            glbAssetPath = SUPERCAR_GLB,
            price = 2800,
            accentColorHex = 0xFFB388FF,
            modelScale = 1.0f,
            baseStats = CarStats(speed = 0.80f, accel = 0.78f, handling = 0.78f, drift = 0.76f),
            description = "Edición insignia sigilo negro obsidiana con detalles cian y potencia máxima.",
            paintPrimaryRgba = floatArrayOf(0.03f, 0.035f, 0.05f, 1f),
            paintSecondaryRgba = floatArrayOf(0.015f, 0.018f, 0.024f, 1f),
            caliperRgba = floatArrayOf(0.0f, 0.92f, 1.0f, 1f),
            rimRgba = floatArrayOf(0.28f, 0.30f, 0.36f, 1f)
        )
    )

    fun byId(id: String): CarSpec = cars.firstOrNull { it.id == id } ?: cars.first()
}
