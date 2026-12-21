package com.tuxunworld.android

import java.io.InputStream
import java.io.PushbackInputStream
import java.util.zip.GZIPInputStream
import kotlin.math.pow

/**
 * Real-Earth template skeleton layer (v6.8.0, Iceland
 * first). The template is a height grid + biome-code
 * grid baked offline from public data (Natural Earth
 * public domain coastline/glaciers, Terrarium public
 * elevation composite with attribution; see CREDITS).
 * Nature only: no cities, roads or buildings.
 *
 * World coordinates: template centre is the origin,
 * 1 block = 1 template cell (about 82 m for Iceland),
 * north is -z. Outside the template the ocean extends
 * forever, so there is no air wall.
 */
object EarthTemplate {
    const val NONE = 0
    const val ICELAND = 1
    const val BEIJING = 3
    const val BEIJING5 = 4
    /** Shanghai inner ring (v6.22.0, on-demand pack). */
    const val SHANGHAI = 5

    /**
     * Removed template id (v6.11.0): Shuizhai town was
     * delisted for low fidelity; its data is gone.
     * Saves carrying this id migrate to the main world
     * (name/seed/inventory/edits kept, position reset
     * to spawn) instead of crashing or losing the save.
     */
    const val REMOVED_SHUIZHAI = 2

    /** Normalise a stored template id (migration). */
    fun migrate(id: Int): Int =
        // Earth 1:1 (id 6, v6.500.0) must survive too:
        // without it ensureEarthLoaded never loaded the
        // L0 elevation grid (all-beach flat spawn, blue
        // map) and Earth saves reloaded as main world
        // (v6.506.0 urgent fix).
        if (id == ICELAND || id == BEIJING ||
            id == BEIJING5 || id == SHANGHAI ||
            id == Earth1to1.TEMPLATE_ID) id else NONE

    fun isRemoved(id: Int): Boolean = id == REMOVED_SHUIZHAI

    const val WIDTH = 8000
    const val HEIGHT = 5543

    /** Spawn on the south-coast lowland grassland. */
    const val SPAWN_X = -400
    const val SPAWN_Z = 1929

    @Volatile
    private var heights: ByteArray? = null

    @Volatile
    private var biomes: ByteArray? = null

    val loaded: Boolean
        get() = heights != null && biomes != null

    /**
     * Bounded grid read (v6.210.0): decompress at most
     * [limit] bytes plus a one-byte probe, so a corrupt
     * or oversized asset is rejected without first
     * inflating unboundedly. Exact-size input returns
     * with no copy; short input returns what arrived
     * and the caller's size require rejects it.
     */
    internal fun readBoundedGrid(
        gz: InputStream,
        limit: Int = WIDTH * HEIGHT
    ): ByteArray {
        val out = ByteArray(limit)
        var n = 0
        // Sniff the gzip magic (v6.511.0): AAPT strips
        // a ".gz" asset suffix and decompresses it at
        // packaging time, so an asset can arrive raw
        // (earth_l0_elev crash). Gzip input behaves
        // exactly as before; raw input reads as-is,
        // still bounded by the limit+1 probe below.
        val push = PushbackInputStream(gz, 2)
        val magic = ByteArray(2)
        var m = 0
        while (m < 2) {
            val r = push.read(magic, m, 2 - m)
            if (r < 0) break
            m += r
        }
        if (m > 0) push.unread(magic, 0, m)
        val isGzip = m == 2 &&
            magic[0] == 0x1F.toByte() &&
            magic[1] == 0x8B.toByte()
        val stream: InputStream =
            if (isGzip) GZIPInputStream(push) else push
        stream.use { input ->
            while (n < limit) {
                val r = input.read(out, n, limit - n)
                if (r < 0) break
                n += r
            }
            if (n == limit && input.read() >= 0) {
                throw IllegalArgumentException(
                    "earth grid oversized"
                )
            }
        }
        return if (n == limit) out else out.copyOf(n)
    }

    /** Load both grids from gzipped asset streams. */
    fun load(heightGz: InputStream, biomeGz: InputStream) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val h = readBoundedGrid(heightGz)
            val b = readBoundedGrid(biomeGz)
            require(h.size == WIDTH * HEIGHT) {
                "earth height grid size ${h.size}"
            }
            require(b.size == WIDTH * HEIGHT) {
                "earth biome grid size ${b.size}"
            }
            heights = h
            biomes = b
        }
    }

    /** Test hook: inject synthetic grids. */
    internal fun injectForTest(h: ByteArray, b: ByteArray) {
        heights = h
        biomes = b
    }

    internal fun clearForTest() {
        heights = null
        biomes = null
    }

    private fun cell(x: Int, z: Int, scale: Float = 1f): Int {
        val tx = kotlin.math.floor(x / scale).toInt() + WIDTH / 2
        val tz = kotlin.math.floor(z / scale).toInt() + HEIGHT / 2
        if (tx !in 0 until WIDTH || tz !in 0 until HEIGHT) {
            return -1
        }
        return tz * WIDTH + tx
    }

    /** Raw biome code at a world column, 0 = ocean. */
    fun codeAt(x: Int, z: Int, scale: Float = 1f): Int {
        val i = cell(x, z, scale)
        if (i < 0) return 0
        return biomes?.get(i)?.toInt()?.and(0xFF) ?: 0
    }

    /** Real elevation in metres at a world column. */
    fun metersAt(x: Int, z: Int, scale: Float = 1f): Float {
        val i = cell(x, z, scale)
        if (i < 0) return -400f
        val v = heights?.get(i)?.toInt()?.and(0xFF) ?: 0
        // u8 quantization: -200..2100 m over 0..255.
        return v / 255f * 2300f - 200f
    }

    /**
     * Surface height in legacy world coordinates (sea
     * level = [World.SEA]). Land follows the design
     * exaggeration (m/2000)^0.8 * 220; seabed shelves
     * down to -40; lakes and rivers sit below water.
     */
    /** Exaggerated land height for an elevation. */
    fun landHeight(m: Float): Int {
        val land = (m / 2000f).toDouble().pow(0.8) * 220.0
        return World.SEA + 2 + land.toInt()
    }

    /**
     * River bed (v6.19.0): carved 3 below the land
     * formula so highland rivers run on the terrain
     * instead of in a sea-level trench; the mouth
     * still meets the sea.
     */
    fun riverBedHeight(m: Float): Int =
        if (m <= 2f) World.SEA - 2
        else maxOf(World.SEA - 2, landHeight(m) - 3)

    /** Lake bed: 2 deeper than a river at same height. */
    fun lakeBedHeight(m: Float): Int =
        maxOf(World.SEA - 2, riverBedHeight(m) - 2)

    /**
     * Waterfall curtain top (v6.19.0): when an
     * upstream river neighbour's bed is at least 8
     * above this column, water sheets down the cliff
     * to here; otherwise no curtain (returns [hi]).
     */
    fun waterfallTop(hi: Int, neighbourBeds: IntArray): Int {
        var top = hi
        for (n in neighbourBeds) if (n > top) top = n
        return if (top - hi >= 8) top else hi
    }

    /** Height for a known code + elevation (pure). */
    fun heightForCode(code: Int, m: Float): Int {
        if (code == 10) return riverBedHeight(m)
        if (code == 9) return lakeBedHeight(m)
        if (code == 0 || m <= 0f) {
            val depth = (-m / 50f).toInt().coerceIn(2, 40)
            return World.SEA - depth
        }
        val glacierBonus = if (code == 5) 6 else 0
        return landHeight(m) + glacierBonus
    }

    fun heightAt(x: Int, z: Int, scale: Float = 1f): Int =
        heightForCode(
            codeAt(x, z, scale), metersAt(x, z, scale)
        )

    /**
     * Height when the caller already sampled the code
     * (v6.20.0): one grid lookup instead of two.
     */
    fun heightAtCode(
        x: Int, z: Int, scale: Float, code: Int
    ): Int = heightForCode(code, metersAt(x, z, scale))

    /**
     * Iceland surface block (v6.31.0): steep grass
     * slopes expose rock, glaciers are snow with
     * deterministic ice crevasse stripes, volcanic
     * ground carries sparse ember blocks. Pure
     * function of code/slope/position.
     */
    fun surfaceFor(
        code: Int, slope: Int, x: Int, z: Int
    ): Int = when {
        code == 5 ->
            if (Math.floorMod(x * 3 + z * 7, 29) < 2) {
                Blocks.ICE
            } else {
                Blocks.SNOW
            }
        (code == 2 || code == 3 || code == 11) &&
            slope >= 6 -> Blocks.STONE
        (code == 7 || code == 8) &&
            Math.floorMod(x * 31 + z * 17, 211) == 0 ->
            Blocks.EMBER_BLOCK
        code == 1 || code == 7 || code == 8 ->
            Blocks.BASALT
        code == 4 -> Blocks.GRAVEL
        code == 6 -> Blocks.SNOW
        code == 0 || code == 9 || code == 10 ->
            Blocks.GRAVEL
        else -> Blocks.GRASS
    }

    /**
     * Sea stack (v6.48.0): sparse basalt pillars in
     * shallow coastal water. 0 = none, else height
     * above sea level in blocks.
     */
    fun seaStackAt(x: Int, z: Int): Int =
        when (Math.floorMod(x * 31 + z * 17, 307)) {
            0 -> 4
            1 -> 3
            2 -> 2
            else -> 0
        }

    /** Game biome for a template biome code. */
    fun biomeForCode(code: Int): Survival.Biome = when (code) {
        1 -> Survival.Biome.BLACK_SAND
        2 -> Survival.Biome.GRASSLAND
        3 -> Survival.Biome.TUNDRA
        4 -> Survival.Biome.GOBI
        5 -> Survival.Biome.GLACIER
        6 -> Survival.Biome.SNOW
        7, 8 -> Survival.Biome.VOLCANO
        9, 10, 12 -> Survival.Biome.WETLAND
        11 -> Survival.Biome.OAK_FOREST
        else -> Survival.Biome.PLAINS
    }

    fun biomeAt(x: Int, z: Int, scale: Float = 1f): Survival.Biome =
        biomeForCode(codeAt(x, z, scale))

    /**
     * Handmade place-name points (v6.17.0) for the pin
     * preview and HUD; the map itself stays label-free.
     * Coordinates are template cells relative to centre,
     * from lon/lat over the -25..-11 / 62.9..67 bbox.
     */
    val PLACES = listOf(
        Triple("雷克雅未克", -2251, 1082),
        Triple("阿克雷里", -51, -987),
        Triple("瓦特纳冰川", 686, 744),
        Triple("黄金瀑布", -1211, 838),
        Triple("黑沙滩", -594, 2096),
        Triple("冰河湖", 1040, 1217),
        Triple("米湖", 577, -879),
        Triple("斯奈山半岛", -2857, 135),
        Triple("西峡湾", -2571, -1284),
        Triple("胡萨维克", 377, -1474),
        Triple("埃伊尔斯塔济", 2063, -433),
        Triple("维克镇", -577, 2068),
        Triple("凯夫拉维克", -2606, 1298),
        Triple("阿斯恰火山", 714, -108),
        Triple("埃亚菲亚德拉冰盖", -926, 1785),
        // South coast / Golden Circle (v6.36.0),
        // same lon/lat -> cell formula as above.
        Triple("蓝湖", -2543, 1447),
        Triple("辛格韦德利", -1789, 933),
        Triple("间歇泉", -1314, 866),
        Triple("塞里雅兰瀑布", -1137, 1799),
        Triple("斯科加瀑布", -863, 1920),
        Triple("钻石沙滩", 1040, 1231),
        Triple("迪霍拉里", -646, 2096),
        Triple("斯奈菲尔冰川", -3303, 190),
        Triple("惠拉盖尔济", -1817, 1298),
        Triple("朗格冰川", -1069, 271),
        Triple("赫伦瀑布", -1703, 338),
        Triple("草帽山", -2691, 14)
    )

    /** Nearest place name within radius cells, or "". */
    fun nameAt(
        x: Int, z: Int, scale: Float = 1f,
        radiusCells: Float = 260f
    ): String {
        val cx = x / scale
        val cz = z / scale
        var best = ""
        var bestD = radiusCells
        for ((name, px, pz) in PLACES) {
            val d = kotlin.math.hypot(cx - px, cz - pz)
            if (d < bestD) {
                bestD = d
                best = name
            }
        }
        return best
    }
}
