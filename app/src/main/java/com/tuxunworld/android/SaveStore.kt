package com.tuxunworld.android

import java.io.File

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
    var generatorVersion: Int = 1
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
    /** Hunger 0..20; old saves load full. */
    var hunger: Float = 20f,
    /** Terrain generator version; old saves default 1 (legacy formula). */
    var generatorVersion: Int = 1,
    /** Exaggerated terrain; only for generator v2 worlds. */
    var exaggerated: Boolean = false,
    /** Villager affection/stock encoding (v1.18.0); old saves empty. */
    var villagers: String = "",
    /** Experience "level:points" (v1.19.0); old saves default 0. */
    var experience: String = ""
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

    fun entrySize(id: String): Long {
        var total = 0L
        val bin = binFile(id)
        val meta = metaFile(id)
        if (bin.exists()) total += bin.length()
        if (meta.exists()) total += meta.length()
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
                decodeMeta(meta.readText())
            } catch (e: Exception) {
                null
            } ?: continue
            entries.add(
                SaveEntry(
                    id, parsed.name, parsed.seed, parsed.updatedAt,
                    entrySize(id), parsed.exaggerated, parsed.generatorVersion
                )
            )
        }
        entries.sortByDescending { it.updatedAt }
        return entries
    }

    fun totalSize(entries: List<SaveEntry>): Long = entries.sumOf { it.sizeBytes }

    fun readWorldBytes(id: String): ByteArray? = try {
        val f = binFile(id)
        if (f.exists()) f.readBytes() else null
    } catch (e: Exception) {
        null
    }

    fun readMeta(id: String): SaveMeta? = try {
        val f = metaFile(id)
        if (f.exists()) decodeMeta(f.readText()) else null
    } catch (e: Exception) {
        null
    }

    fun write(id: String, worldBytes: ByteArray, meta: SaveMeta) {
        dir.mkdirs()
        binFile(id).writeBytes(worldBytes)
        metaFile(id).writeText(encodeMeta(meta))
    }

    fun rename(id: String, newName: String): Boolean {
        val meta = readMeta(id) ?: return false
        meta.name = sanitizeName(newName)
        return try {
            metaFile(id).writeText(encodeMeta(meta))
            true
        } catch (e: Exception) {
            false
        }
    }

    fun delete(id: String): Boolean {
        val a = binFile(id).delete()
        val b = metaFile(id).delete()
        return a || b
    }

    fun newId(): String =
        "w" + System.currentTimeMillis().toString(36) +
            (0..9999).random().toString(36)

    companion object {
        const val MAX_SAVES = 10000

        fun sanitizeName(name: String): String {
            val cleaned = name.replace(Regex("[\\r\\n=]"), " ").trim()
            return if (cleaned.isEmpty()) "未命名世界" else cleaned.take(40)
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
            appendLine("inventory=${meta.inventory}")
            appendLine("creative=${meta.creative}")
            appendLine("hotbar=${meta.hotbar}")
            appendLine("legacyPos=${meta.legacyPos}")
            appendLine("health=${meta.health}")
            appendLine("durability=${meta.durability}")
            appendLine("hasRespawn=${meta.hasRespawn}")
            appendLine("respawnX=${meta.respawnX}")
            appendLine("respawnY=${meta.respawnY}")
            appendLine("respawnZ=${meta.respawnZ}")
            appendLine("hunger=${meta.hunger}")
            appendLine("generatorVersion=${meta.generatorVersion}")
            appendLine("exaggerated=${meta.exaggerated}")
            appendLine("villagers=${meta.villagers}")
            appendLine("experience=${meta.experience}")
        }

        fun decodeMeta(text: String): SaveMeta {
            val map = HashMap<String, String>()
            for (line in text.lineSequence()) {
                val idx = line.indexOf('=')
                if (idx > 0) map[line.substring(0, idx).trim()] =
                    line.substring(idx + 1).trim()
            }
            val meta = SaveMeta()
            meta.name = sanitizeName(map["name"] ?: "世界")
            meta.seed = map["seed"]?.toLongOrNull() ?: 0L
            meta.updatedAt = map["updatedAt"]?.toLongOrNull() ?: 0L
            fun finite(key: String, fallback: Float): Float {
                val v = map[key]?.toFloatOrNull() ?: return fallback
                return if (v.isFinite()) v else fallback
            }
            meta.px = finite("px", 0f)
            meta.py = finite("py", 0f)
            meta.pz = finite("pz", 0f)
            meta.yaw = finite("yaw", 0.6f)
            meta.pitch = finite("pitch", -0.08f)
                .coerceIn(-1.55f, 1.55f)
            meta.timeOfDay = finite("timeOfDay", 0.08f)
            meta.fly = map["fly"] == "true"
            meta.selected = map["selected"]?.toIntOrNull() ?: 0
            meta.inventory = map["inventory"] ?: ""
            meta.creative = map["creative"] == "true"
            meta.hotbar = map["hotbar"] ?: ""
            meta.legacyPos = map["legacyPos"] == "true"
            meta.health = (map["health"]?.toIntOrNull() ?: 20).coerceIn(1, 20)
            meta.durability = map["durability"] ?: ""
            meta.hasRespawn = map["hasRespawn"] == "true"
            meta.respawnX = finite("respawnX", 0f)
            meta.respawnY = finite("respawnY", 0f)
            meta.respawnZ = finite("respawnZ", 0f)
            meta.hunger = finite("hunger", 20f).coerceIn(0f, 20f)
            meta.generatorVersion =
                (map["generatorVersion"]?.toIntOrNull() ?: 1).coerceIn(1, 7)
            meta.exaggerated = map["exaggerated"] == "true"
            meta.villagers = map["villagers"] ?: ""
            meta.experience = map["experience"] ?: ""
            return meta
        }
    }
}
