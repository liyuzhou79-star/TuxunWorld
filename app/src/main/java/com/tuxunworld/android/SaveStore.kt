package com.tuxunworld.android

import java.io.File
import java.io.FileOutputStream

/** One saved world in the save list. */
data class SaveEntry(
    val id: String,
    var name: String,
    val seed: Long,
    var updatedAt: Long,
    var sizeBytes: Long = 0L,
    /** Exaggerated-terrain world (v1.3.0); old saves default false. */
    var exaggerated: Boolean = false,
    /** Terrain generator version; old saves default 1 (legacy). */
    var generatorVersion: Int = 1,
    /** Exaggerated level 0.1..10 (v1.24.0); old saves default 0.3. */
    var exaggeratedLevel: Float = TerrainScale.DEFAULT_LEVEL,
    /** Minecarts "dim,x,y,z,vx,vz;..." (v1.27.0); old saves empty. */
    var carts: String = "",
    /** Underground depth (v1.75.0); old saves keep 15. */
    var undergroundDepth: Int = TerrainScale.LEGACY_DEPTH,
    /** Template id (v6.10.0); old saves 0 = main world. */
    var earthTemplate: Int = 0,
    var earthScale: Float = 1f
)

/** Player + inventory state stored alongside a world's block edits. */
data class SaveMeta(
    var name: String = "世界",
    var seed: Long = 0L,
    var updatedAt: Long = 0L,
    var px: Float = 0f,
    var py: Float = 0f,
    var pz: Float = 0f,
    var yaw: Float = 0.6f,
    var pitch: Float = -0.08f,
    var timeOfDay: Float = 0.08f,
    var fly: Boolean = false,
    var selected: Int = 0,
    var inventory: String = "",
    var creative: Boolean = false,
    var hotbar: String = "",
    /** Custom bag layout (v6.137.0); old saves empty. */
    var bagLayout: String = "",
    /** True when player position still uses pre-infinite island coordinates. */
    var legacyPos: Boolean = false,
    /** Survival health 0..20; old saves without the field load full. */
    var health: Int = 20,
    /** Tool durability encoding; old saves load full durability. */
    var durability: String = "",
    /** Bed respawn point; hasRespawn=false means world spawn. */
    var hasRespawn: Boolean = false,
    var respawnX: Float = 0f,
    var respawnY: Float = 0f,
    var respawnZ: Float = 0f,
    /** Map marker pin (v1.25.0); old saves load unmarked. */
    var hasMapMarker: Boolean = false,
    var mapMarkerX: Float = 0f,
    var mapMarkerZ: Float = 0f,
    /** Hunger 0..20; old saves load full. */
    var hunger: Float = 20f,
    /** Terrain generator version; old saves default 1 (legacy formula). */
    var generatorVersion: Int = 1,
    /** Exaggerated terrain; only for generator v2 worlds. */
    var exaggerated: Boolean = false,
    /** Villager affection/stock encoding (v1.18.0); old saves empty. */
    var villagers: String = "",
    /** Experience "level:points" (v1.19.0); old saves default 0. */
    var experience: String = "",
    /** Current dimension 0=main 1=star-sand (v1.20.0); old saves 0. */
    var dimension: Int = 0,
    /** Saved position in the main world while in the dimension. */
    var mainX: Float = 0f,
    var mainY: Float = 0f,
    var mainZ: Float = 0f,
    var hasMainPos: Boolean = false,
    /** Saved position in the dimension while in the main world. */
    var dimX: Float = 0f,
    var dimY: Float = 0f,
    var dimZ: Float = 0f,
    var hasDimPos: Boolean = false,
    /** Exaggerated level 0.1..10 (v1.24.0); old saves default 0.3. */
    var exaggeratedLevel: Float = TerrainScale.DEFAULT_LEVEL,
    /** Minecarts "dim,x,y,z,vx,vz;..." (v1.27.0); old saves empty. */
    var carts: String = "",
    /** Explored chunks "cx,cz;..." per save (v1.27.0). */
    var explored: String = "",
    /** Underground depth (v1.75.0); old saves keep 15. */
    var undergroundDepth: Int = TerrainScale.LEGACY_DEPTH,
    /**
     * Double player position (v1.81.0 far coordinates):
     * Float px/pz text snaps to whole blocks at 10M
     * (spacing 1), so reload drifted up to half a
     * block. pxD/pzD carry the exact Double; NaN =
     * absent (old save), readers fall back to px/pz.
     * Old versions ignore the unknown keys and keep
     * reading px/pz, so downgrading still works.
     * main/dim positions get the same treatment.
     */
    var pxD: Double = Double.NaN,
    var pzD: Double = Double.NaN,
    var mainXD: Double = Double.NaN,
    var mainZD: Double = Double.NaN,
    var dimXD: Double = Double.NaN,
    var dimZD: Double = Double.NaN,
    /** Double respawn/marker (v6.97.0); NaN = old save. */
    var respawnXD: Double = Double.NaN,
    var respawnZD: Double = Double.NaN,
    var mapMarkerXD: Double = Double.NaN,
    var mapMarkerZD: Double = Double.NaN,
    /** Mansion visited/killed-guard state (v1.86.0). */
    var mansionState: String = "",
    /** Chest contents by position (v1.87.0); old saves empty,
     *  old versions ignore the unknown key. */
    var chests: String = "",
    /** Abstract stacking (v3.4.0); old saves off. */
    var abstractProb: Float = 0f,
    var abstractArea: Float = 1f,
    var abstractLayers: Int = 3,
    var abstractLayerHeight: Int = 18,
    /** Real-Earth template id (v6.8.0); old saves 0. */
    var earthTemplate: Int = 0,
    var earthScale: Float = 1f,
    /**
     * Set on decode when the save used the removed
     * town template (v6.11.0): earthTemplate already
     * migrated to the main world; the loader resets
     * the player to spawn. Never written back.
     */
    var migratedRemovedTemplate: Boolean = false
)

/**
 * Multi-save storage: one `<id>.bin` (block edits) + `<id>.meta`
 * (key=value player state) per world under filesDir/saves.
 * Listing only stats file lengths, so even 10000 saves list quickly;
 * sizes are cached on the entries and refreshed after rename/load/delete.
 */
class SaveStore(private val dir: File) {

    init {
        dir.mkdirs()
    }

    private fun binFile(id: String) = File(dir, "$id.bin")
    private fun metaFile(id: String) = File(dir, "$id.meta")
    /** Star-sand dimension edits (v1.20.0), same format as .bin. */
    private fun dimFile(id: String) = File(dir, "$id.dim")

    fun entrySize(id: String): Long {
        var total = 0L
        val bin = binFile(id)
        val meta = metaFile(id)
        if (bin.exists()) total += bin.length()
        if (meta.exists()) total += meta.length()
        val dim = dimFile(id)
        if (dim.exists()) total += dim.length()
        return total
    }

    /** All saves, most recently played first. Cheap: no file contents read
     *  except the small meta files for name/seed/updated. */
    fun list(): List<SaveEntry> {
        val metas = dir.listFiles { f -> f.name.endsWith(".meta") } ?: return emptyList()
        val entries = ArrayList<SaveEntry>(metas.size)
        for (meta in metas) {
            val id = meta.name.removeSuffix(".meta")
            val parsed = try {
                // A corrupt/huge meta must not be read whole (v1.22.0).
                if (meta.length() > MAX_META_BYTES) null
                else decodeMetaSummary(meta.readText())
            } catch (e: Exception) {
                null
            } ?: continue
            entries.add(
                SaveEntry(
                    id, parsed.name, parsed.seed, parsed.updatedAt,
                    entrySize(id), parsed.exaggerated, parsed.generatorVersion,
                    parsed.exaggeratedLevel,
                    undergroundDepth = parsed.undergroundDepth,
                    earthTemplate = parsed.earthTemplate,
                    earthScale = parsed.earthScale
                )
            )
        }
        entries.sortByDescending { it.updatedAt }
        return entries
    }

    fun totalSize(entries: List<SaveEntry>): Long = entries.sumOf { it.sizeBytes }

    fun readWorldBytes(id: String): ByteArray? = try {
        val f = binFile(id)
        // Size cap (v6.195.0): meta reads were capped
        // at 2MB but the world bin read whole into
        // memory unbounded; a corrupt oversized file
        // could OOM the load. 64MB is ten million
        // edits, far past any legit save.
        if (f.exists() && f.length() <= MAX_WORLD_FILE_BYTES) {
            f.readBytes()
        } else {
            null
        }
    } catch (e: Exception) {
        null
    }

    fun readMeta(id: String): SaveMeta? = try {
        val f = metaFile(id)
        if (f.exists() && f.length() <= MAX_META_BYTES) {
            decodeMeta(f.readText())
        } else {
            null
        }
    } catch (e: Exception) {
        null
    }

    fun write(id: String, worldBytes: ByteArray, meta: SaveMeta) {
        dir.mkdirs()
        // Atomic replace (v1.22.0 audit): the old direct overwrite
        // truncated the save first, so a kill/power loss mid-write
        // destroyed the whole world. Write a temp file, fsync, then
        // rename over the target; a failed rename keeps the old save.
        writeAtomic(binFile(id), worldBytes)
        writeAtomic(metaFile(id), encodeMeta(meta).toByteArray(Charsets.UTF_8))
    }

    private fun writeAtomic(target: File, bytes: ByteArray) {
        val tmp = File(dir, target.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.flush()
            try {
                out.fd.sync()
            } catch (e: Exception) {
                // fsync is best-effort on some filesystems.
            }
        }
        if (!tmp.renameTo(target)) {
            // Rename-over can fail on exotic filesystems: only then
            // fall back to a direct copy, and clean the temp up.
            target.writeBytes(bytes)
            tmp.delete()
        }
    }

    /** Dimension edits; null bytes removes nothing (keeps old file). */
    fun writeDim(id: String, dimBytes: ByteArray?) {
        if (dimBytes == null) return
        dir.mkdirs()
        writeAtomic(dimFile(id), dimBytes)
    }

    fun readDimBytes(id: String): ByteArray? = try {
        val f = dimFile(id)
        if (f.exists() && f.length() <= MAX_WORLD_FILE_BYTES) {
            f.readBytes()
        } else {
            null
        }
    } catch (e: Exception) {
        null
    }

    fun rename(id: String, newName: String): Boolean {
        val meta = readMeta(id) ?: return false
        meta.name = sanitizeName(newName)
        return try {
            writeAtomic(metaFile(id), encodeMeta(meta).toByteArray(Charsets.UTF_8))
            true
        } catch (e: Exception) {
            false
        }
    }

    fun delete(id: String): Boolean {
        val a = binFile(id).delete()
        val b = metaFile(id).delete()
        val c = dimFile(id).delete()
        File(dir, "$id.bin.tmp").delete()
        File(dir, "$id.meta.tmp").delete()
        File(dir, "$id.dim.tmp").delete()
        return a || b || c
    }

    fun newId(): String =
        "w" + System.currentTimeMillis().toString(36) +
            (0..9999).random().toString(36)

    companion object {
        const val MAX_SAVES = 10000
        /**
         * Meta read cap (v6.96.0): was 256KB, but the
         * chests field alone may hold 262144 chars and
         * explored 120000, so a long-played save wrote
         * a meta it could never read back and vanished
         * from the list. 2MB still caps corrupt reads;
         * encodeMeta truncates every field to its decode
         * cap so written metas always fit.
         */
        const val MAX_META_BYTES = 2 * 1024 * 1024L
        const val MAX_WORLD_FILE_BYTES = 64L * 1024 * 1024
        // Summary keys hoist (v6.474.0): built once.
        private val SUMMARY_WANTED = setOf(
            "name", "seed", "updatedAt",
            "generatorVersion", "exaggerated",
            "exaggeratedLevel", "undergroundDepth",
            "earthTemplate", "earthScale"
        )

        fun sanitizeName(name: String): String {
            // Manual scan (v6.488.0): no Regex
            // matcher or replace/trim copies on
            // every save-list decode; bad chars
            // become spaces, bounds and the
            // 40-char cap are unchanged.
            var start = 0
            var end = name.length
            while (start < end &&
                (name[start].isWhitespace() ||
                    name[start] == '=')
            ) start++
            while (end > start &&
                (name[end - 1].isWhitespace() ||
                    name[end - 1] == '=')
            ) end--
            if (start >= end) return "未命名世界"
            val capped = minOf(end, start + 40)
            var bad = false
            for (i in start until capped) {
                val c = name[i]
                if (c == '\r' || c == '\n' || c == '=') {
                    bad = true
                    break
                }
            }
            if (!bad) return name.substring(start, capped)
            val sb = StringBuilder(capped - start)
            for (i in start until capped) {
                val c = name[i]
                sb.append(
                    if (c == '\r' || c == '\n' || c == '=')
                        ' ' else c
                )
            }
            return sb.toString()
        }

        /** Human size: B / KB / MB / GB with one decimal where useful. */
        fun formatSize(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format("%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024) return String.format("%.2f MB", mb)
            return String.format("%.2f GB", mb / 1024.0)
        }

        fun encodeMeta(meta: SaveMeta): String = buildString {
            appendLine("name=${sanitizeName(meta.name)}")
            appendLine("seed=${meta.seed}")
            appendLine("updatedAt=${meta.updatedAt}")
            appendLine("px=${meta.px}")
            appendLine("py=${meta.py}")
            appendLine("pz=${meta.pz}")
            appendLine("yaw=${meta.yaw}")
            appendLine("pitch=${meta.pitch}")
            appendLine("timeOfDay=${meta.timeOfDay}")
            appendLine("fly=${meta.fly}")
            appendLine("selected=${meta.selected}")
            appendLine("inventory=${meta.inventory.take(8192)}")
            appendLine("creative=${meta.creative}")
            appendLine("hotbar=${meta.hotbar.take(1024)}")
            appendLine("bagLayout=${meta.bagLayout.take(1024)}")
            appendLine("legacyPos=${meta.legacyPos}")
            appendLine("health=${meta.health}")
            appendLine("durability=${meta.durability.take(8192)}")
            appendLine("hasRespawn=${meta.hasRespawn}")
            appendLine("respawnX=${meta.respawnX}")
            appendLine("respawnY=${meta.respawnY}")
            appendLine("respawnZ=${meta.respawnZ}")
            appendLine("hasMapMarker=${meta.hasMapMarker}")
            appendLine("mapMarkerX=${meta.mapMarkerX}")
            appendLine("mapMarkerZ=${meta.mapMarkerZ}")
            appendLine("hunger=${meta.hunger}")
            appendLine("generatorVersion=${meta.generatorVersion}")
            appendLine("exaggerated=${meta.exaggerated}")
            appendLine("exaggeratedLevel=${meta.exaggeratedLevel}")
            appendLine("villagers=${meta.villagers.take(98304)}")
            appendLine("experience=${meta.experience}")
            appendLine("dimension=${meta.dimension}")
            appendLine("hasMainPos=${meta.hasMainPos}")
            appendLine("mainX=${meta.mainX}")
            appendLine("mainY=${meta.mainY}")
            appendLine("mainZ=${meta.mainZ}")
            appendLine("hasDimPos=${meta.hasDimPos}")
            appendLine("dimX=${meta.dimX}")
            appendLine("dimY=${meta.dimY}")
            appendLine("dimZ=${meta.dimZ}")
            appendLine("carts=${meta.carts.take(4096)}")
            appendLine("explored=${meta.explored.take(120000)}")
            appendLine("mansionState=${meta.mansionState.take(8192)}")
            appendLine("chests=${meta.chests.take(262144)}")
            appendLine("undergroundDepth=${meta.undergroundDepth}")
            appendLine("abstractProb=${meta.abstractProb}")
            appendLine("abstractArea=${meta.abstractArea}")
            appendLine("abstractLayers=${meta.abstractLayers}")
            appendLine(
                "abstractLayerHeight=${meta.abstractLayerHeight}"
            )
            appendLine("earthTemplate=${meta.earthTemplate}")
            appendLine("earthScale=${meta.earthScale}")
            // Double positions (v1.81.0): only written
            // when present, old readers ignore them.
            if (meta.pxD.isFinite()) {
                appendLine("pxD=${meta.pxD}")
            }
            if (meta.pzD.isFinite()) {
                appendLine("pzD=${meta.pzD}")
            }
            if (meta.mainXD.isFinite()) {
                appendLine("mainXD=${meta.mainXD}")
            }
            if (meta.mainZD.isFinite()) {
                appendLine("mainZD=${meta.mainZD}")
            }
            if (meta.dimXD.isFinite()) {
                appendLine("dimXD=${meta.dimXD}")
            }
            if (meta.dimZD.isFinite()) {
                appendLine("dimZD=${meta.dimZD}")
            }
            if (meta.respawnXD.isFinite()) {
                appendLine("respawnXD=${meta.respawnXD}")
            }
            if (meta.respawnZD.isFinite()) {
                appendLine("respawnZD=${meta.respawnZD}")
            }
            if (meta.mapMarkerXD.isFinite()) {
                appendLine("mapMarkerXD=${meta.mapMarkerXD}")
            }
            if (meta.mapMarkerZD.isFinite()) {
                appendLine("mapMarkerZD=${meta.mapMarkerZD}")
            }
        }

        /**
         * List-only meta parse (v6.112.0): the save
         * list needs nine small fields, but full
         * decode copied every big field (chests,
         * explored, villagers) into a map per save.
         * Filtering first keeps the exact same
         * clamping/migration in [decodeMeta].
         */
        fun decodeMetaSummary(text: String): SaveMeta {
            // Range scan (v6.474.0): walk lines in
            // place, compare the trimmed key range
            // against SUMMARY_WANTED, no per-line
            // or key substring; kept lines and
            // decodeMeta clamping are unchanged.
            val kept = StringBuilder()
            var start = 0
            while (start < text.length) {
                var end = start
                while (end < text.length &&
                    text[end] != '\n' && text[end] != '\r'
                ) end++
                val idx = text.indexOf('=', start)
                if (idx > start && idx < end) {
                    var ks = start
                    var ke = idx
                    while (ks < ke &&
                        text[ks].isWhitespace()) ks++
                    while (ke > ks &&
                        text[ke - 1].isWhitespace()) ke--
                    var wanted = false
                    for (key in SUMMARY_WANTED) {
                        if (ke - ks == key.length &&
                            text.regionMatches(
                                ks, key, 0, key.length)
                        ) {
                            wanted = true
                            break
                        }
                    }
                    if (wanted) {
                        kept.append(text, start, end)
                            .append('\n')
                    }
                }
                start = if (end + 1 < text.length &&
                    text[end] == '\r' &&
                    text[end + 1] == '\n'
                ) end + 2 else end + 1
            }
            return decodeMeta(kept.toString())
        }

        fun decodeMeta(text: String): SaveMeta {
            // Range scan (v6.478.0): walk lines in
            // place and substring only the trimmed
            // key/value ranges, no per-line string
            // or trim copies; entries, overwrite
            // order and clamping are unchanged.
            val map = HashMap<String, String>()
            var start = 0
            while (start <= text.length) {
                var end = start
                while (end < text.length &&
                    text[end] != '\n' && text[end] != '\r'
                ) end++
                val idx = text.indexOf('=', start)
                if (idx > start && idx < end) {
                    var ks = start
                    var ke = idx
                    while (ks < ke &&
                        text[ks].isWhitespace()) ks++
                    while (ke > ks &&
                        text[ke - 1].isWhitespace()) ke--
                    var vs = idx + 1
                    var ve = end
                    while (vs < ve &&
                        text[vs].isWhitespace()) vs++
                    while (ve > vs &&
                        text[ve - 1].isWhitespace()) ve--
                    map[text.substring(ks, ke)] =
                        text.substring(vs, ve)
                }
                if (end >= text.length) break
                start = if (end + 1 < text.length &&
                    text[end] == '\r' &&
                    text[end + 1] == '\n'
                ) end + 2 else end + 1
            }
            val meta = SaveMeta()
            meta.name = sanitizeName(map["name"] ?: "世界")
            meta.seed = map["seed"]?.toLongOrNull() ?: 0L
            meta.updatedAt = map["updatedAt"]?.toLongOrNull() ?: 0L
            fun finite(key: String, fallback: Float): Float {
                val v = map[key]?.toFloatOrNull() ?: return fallback
                return if (v.isFinite()) v else fallback
            }
            // Clamp corrupt coordinates (v1.22.0): finite but absurd
            // values would strand the player outside the world.
            meta.px = finite("px", 0f).coerceIn(-1e7f, 1e7f)
            meta.py = finite("py", 0f).coerceIn(0f, 4096f)
            meta.pz = finite("pz", 0f).coerceIn(-1e7f, 1e7f)
            // Yaw normalised (v6.174.0): touch look
            // accumulates without bound and a corrupt
            // finite yaw (1e30) fed a per-turn while
            // loop in turn-rate prefetch. Same heading,
            // wrapped to -pi..pi.
            meta.yaw = GlWorldState.sanitizeYaw(
                finite("yaw", 0.6f)
            )
            meta.pitch = finite("pitch", -0.08f)
                .coerceIn(-1.55f, 1.55f)
            meta.timeOfDay = finite("timeOfDay", 0.08f).let {
                val t = it % 1f
                if (t < 0f) t + 1f else t
            }
            meta.fly = map["fly"] == "true"
            meta.selected = (map["selected"]?.toIntOrNull() ?: 0).coerceIn(0, 11)
            meta.inventory = (map["inventory"] ?: "").take(8192)
            meta.creative = map["creative"] == "true"
            meta.hotbar = (map["hotbar"] ?: "").take(1024)
            meta.bagLayout = (map["bagLayout"] ?: "").take(1024)
            meta.legacyPos = map["legacyPos"] == "true"
            meta.health = (map["health"]?.toIntOrNull() ?: 20).coerceIn(1, 20)
            meta.durability = (map["durability"] ?: "").take(8192)
            meta.hasRespawn = map["hasRespawn"] == "true"
            meta.respawnX = finite("respawnX", 0f).coerceIn(-1e7f, 1e7f)
            meta.respawnY = finite("respawnY", 0f).coerceIn(0f, 4096f)
            meta.respawnZ = finite("respawnZ", 0f).coerceIn(-1e7f, 1e7f)
            meta.hasMapMarker = map["hasMapMarker"] == "true"
            meta.mapMarkerX = finite("mapMarkerX", 0f)
                .coerceIn(-1e7f, 1e7f)
            meta.mapMarkerZ = finite("mapMarkerZ", 0f)
                .coerceIn(-1e7f, 1e7f)
            meta.hunger = finite("hunger", 20f).coerceIn(0f, 20f)
            meta.generatorVersion =
                (map["generatorVersion"]?.toIntOrNull() ?: 1).coerceIn(1, 65)
            meta.exaggerated = map["exaggerated"] == "true"
            meta.exaggeratedLevel = TerrainScale.clampLevel(
                map["exaggeratedLevel"]?.toFloatOrNull()
                    ?: TerrainScale.DEFAULT_LEVEL
            )
            meta.abstractProb =
                finite("abstractProb", 0f).coerceIn(0f, 1f)
            meta.abstractArea =
                finite("abstractArea", 1f).coerceIn(0.4f, 3f)
            meta.abstractLayers =
                (map["abstractLayers"]?.toIntOrNull() ?: 3)
                    .coerceIn(1, 6)
            meta.abstractLayerHeight =
                (map["abstractLayerHeight"]?.toIntOrNull()
                    ?: 18).coerceIn(6, 48)
            val rawTemplate =
                map["earthTemplate"]?.toIntOrNull() ?: 0
            meta.migratedRemovedTemplate =
                EarthTemplate.isRemoved(rawTemplate)
            meta.earthTemplate = EarthTemplate.migrate(rawTemplate)
            meta.earthScale =
                finite("earthScale", 1f).coerceIn(0.5f, 2f)
            meta.villagers = (map["villagers"] ?: "").take(98304)
            // Cap like every sibling field (v6.189.0):
            // a legit value is "level:points", a dozen
            // chars; this was the one uncapped field.
            meta.experience =
                (map["experience"] ?: "").take(64)
            meta.dimension =
                (map["dimension"]?.toIntOrNull() ?: 0).coerceIn(0, 1)
            meta.hasMainPos = map["hasMainPos"] == "true"
            meta.mainX = finite("mainX", 0f).coerceIn(-1e7f, 1e7f)
            meta.mainY = finite("mainY", 0f).coerceIn(0f, 4096f)
            meta.mainZ = finite("mainZ", 0f).coerceIn(-1e7f, 1e7f)
            meta.hasDimPos = map["hasDimPos"] == "true"
            meta.dimX = finite("dimX", 0f).coerceIn(-1e7f, 1e7f)
            meta.dimY = finite("dimY", 0f).coerceIn(0f, 4096f)
            meta.dimZ = finite("dimZ", 0f).coerceIn(-1e7f, 1e7f)
            // Cap a corrupt carts field; Rail.decodeCarts validates
            // every entry and drops the bad ones (v1.27.0).
            meta.carts = (map["carts"] ?: "").take(4096)
            // Explored map per save (v1.27.0); old saves start
            // unexplored. Cap corrupt data; ExploredMap drops
            // bad entries.
            meta.explored = (map["explored"] ?: "").take(120000)
            meta.mansionState =
                (map["mansionState"] ?: "").take(8192)
            // Chest contents (v1.87.0); ChestStore.decode
            // validates every entry and caps the count.
            meta.chests = (map["chests"] ?: "").take(262144)
            // Underground depth (v1.75.0): missing or corrupt
            // values clamp to a legal depth; pre-v12 saves
            // keep the legacy 15 and their exact terrain.
            meta.undergroundDepth = TerrainScale.clampDepth(
                map["undergroundDepth"]?.toIntOrNull()
                    ?: TerrainScale.LEGACY_DEPTH
            )
            if (meta.generatorVersion < 12) {
                meta.undergroundDepth =
                    TerrainScale.LEGACY_DEPTH
            }
            // Double positions (v1.81.0): absent or
            // corrupt stays NaN and readers fall back
            // to the Float fields; clamped to the same
            // world bound as px/pz.
            fun finiteD(key: String): Double {
                val v = map[key]?.toDoubleOrNull()
                    ?: return Double.NaN
                return if (v.isFinite()) {
                    v.coerceIn(-2e7, 2e7)
                } else {
                    Double.NaN
                }
            }
            meta.pxD = finiteD("pxD")
            meta.pzD = finiteD("pzD")
            meta.mainXD = finiteD("mainXD")
            meta.mainZD = finiteD("mainZD")
            meta.dimXD = finiteD("dimXD")
            meta.dimZD = finiteD("dimZD")
            meta.respawnXD = finiteD("respawnXD")
            meta.respawnZD = finiteD("respawnZD")
            meta.mapMarkerXD = finiteD("mapMarkerXD")
            meta.mapMarkerZD = finiteD("mapMarkerZD")
            return meta
        }
    }
}

/**
 * Serial background save writer (v1.50.0). Encoding a world's
 * edits plus two or three atomic writes with fsync used to run
 * on the main thread inside the debounced save, a visible
 * spike that grew with every block the player placed. The
 * main thread now captures an immutable snapshot and enqueues
 * the encode+write here; one daemon worker runs tasks in
 * order. A still-queued task for the same save id is replaced
 * by the newer one (only the latest state is worth writing),
 * while tasks for different saves queue up and are never
 * dropped, so switching worlds cannot lose the old world's
 * pending save. [flush] blocks until the queue drains and is
 * called before pause/destroy/load/delete/rename, restoring
 * the old synchronous guarantee exactly where it matters.
 * A failing task never wedges the queue.
 */
class SaveWriteQueue {
    private class Task(val id: String, val run: () -> Unit)

    private val lock = Object()
    private val queue = ArrayDeque<Task>()
    private var running = false
    private var worker: Thread? = null

    /** Enqueue [run] for save [id], replacing a queued older
     *  task for the same id. Returns immediately. */
    fun enqueue(id: String, run: () -> Unit) {
        synchronized(lock) {
            val existing = queue.indexOfFirst { it.id == id }
            if (existing >= 0) {
                queue[existing] = Task(id, run)
            } else {
                queue.addLast(Task(id, run))
            }
            if (worker == null) {
                worker = Thread({ loop() }, "tuxunworld-save")
                    .apply { isDaemon = true; start() }
            }
            lock.notifyAll()
        }
    }

    /** Block until every queued and running task finished. */
    fun flush() {
        synchronized(lock) {
            while (queue.isNotEmpty() || running) {
                try {
                    lock.wait()
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return
                }
            }
        }
    }

    /** Queued (not yet running) task count; tests/diagnostics. */
    fun pendingCount(): Int = synchronized(lock) { queue.size }

    private fun loop() {
        while (true) {
            val task: Task
            synchronized(lock) {
                while (queue.isEmpty()) {
                    try {
                        lock.wait()
                    } catch (e: InterruptedException) {
                        // Daemon worker: keep waiting for work.
                    }
                }
                task = queue.removeFirst()
                running = true
            }
            try {
                task.run()
            } catch (e: Throwable) {
                // Saving must never crash the game or the queue.
            }
            synchronized(lock) {
                running = false
                lock.notifyAll()
            }
        }
    }
}
