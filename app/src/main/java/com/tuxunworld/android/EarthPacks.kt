package com.tuxunworld.android

import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * Earth 1:1 on-demand data packs (v6.505.0).
 * Big data never ships in the APK: packs are hosted
 * as GitHub Release assets, downloaded from the Earth
 * template detail page into filesDir/template-packs,
 * SHA-256 verified against the pinned digest before
 * use, and a corrupt pack is deleted, never loaded.
 * The coarse Earth stays playable with no pack at all;
 * packs only add detail (place names first).
 */
object EarthPacks {
    data class Pack(
        val id: String,
        val file: String,
        val url: String,
        val sha256: String,
        val approxBytes: Long,
        val label: String,
        val detail: String
    )

    /** GeoNames cities15000 place pack (CC BY 4.0). */
    val PLACES_L1 = Pack(
        id = "places_l1",
        file = "earth_places_l1",
        url = "https://github.com/liyuzhou79-star/" +
            "TuxunWorld/releases/download/v6.505.0/" +
            "earth_places_l1",
        sha256 = "1895acdd84a03f40f18a191247ad0d9f" +
            "cde7037bd0c66207f67b3f938db77a9c",
        approxBytes = 659_000L,
        label = "地名包",
        detail = "全球 34298 个城市小镇地名" +
            "（GeoNames，约 0.7MB，按需下载）"
    )

    /**
     * Meizhou roads+buildings pack (v6.506.0): real
     * OpenStreetMap data (ODbL 1.0, separate pack and
     * declaration, attribution in CREDITS and in the
     * pack header), about 6x6 km around spawn.
     */
    val MEIZHOU_CITY = Pack(
        id = "meizhou_city",
        file = "earth_meizhou_city",
        url = "https://github.com/liyuzhou79-star/" +
            "TuxunWorld/releases/download/v6.506.0/" +
            "earth_meizhou_city",
        sha256 = "39aa384bb108df9ae7d6ae9c16891741" +
            "2dd35f95b3a041d5d493801fa5ab88b3",
        approxBytes = 107_000L,
        label = "梅州道路建筑包",
        detail = "梅州出生点周边真实道路与建筑" +
            "（OpenStreetMap，约 0.1MB，按需下载）"
    )

    /**
     * Meizhou fine-elevation region pack (v6.509.0):
     * Terrarium z12 real elevation (~30 m class)
     * resampled to tile-pyramid level 7, 16 tiles
     * covering ~78x78 km around spawn. TWET1
     * container, unpacks to filesDir/earth-tiles.
     * Attribution in CREDITS.
     */
    val MEIZHOU_ELEV = Pack(
        id = "meizhou_elev",
        file = "earth_meizhou_elev",
        url = "https://github.com/liyuzhou79-star/" +
            "TuxunWorld/releases/download/v6.509.0/" +
            "earth_meizhou_elev",
        sha256 = "8a62eaf395358c318dbfc45fafe6993719bed402ee278f0c9505da4402e61324",
        approxBytes = 4_470_000L,
        label = "梅州细高程包",
        detail = "梅州周边约78×78公里真实高程" +
            "（约30米级，Terrarium，按需下载）"
    )

    val CATALOG = listOf(
        PLACES_L1, MEIZHOU_CITY, MEIZHOU_ELEV
    )

    /** Hard cap so a bad pack cannot OOM the parser. */
    const val MAX_PLACES = 60_000
    const val MAX_PACK_BYTES = 16_000_000L

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun verify(bytes: ByteArray, pack: Pack): Boolean =
        bytes.size.toLong() in 1..MAX_PACK_BYTES &&
            sha256Hex(bytes) == pack.sha256

    /**
     * Parse the gzipped TSV place pack:
     * name \t lonE5 \t latE5 \t pop \t capital(0/1).
     * Malformed lines are skipped, never fatal.
     */
    fun parsePlaces(gz: InputStream): List<Earth1to1.Place> {
        val out = ArrayList<Earth1to1.Place>(4096)
        GZIPInputStream(gz).bufferedReader(
            Charsets.UTF_8
        ).useLines { lines ->
            for (line in lines) {
                if (out.size >= MAX_PLACES) break
                val f = line.split('\t')
                if (f.size < 5 || f[0].isEmpty()) continue
                val lon = f[1].toIntOrNull() ?: continue
                val lat = f[2].toIntOrNull() ?: continue
                val pop = f[3].toIntOrNull() ?: continue
                if (lon !in -18_000_000..18_000_000) continue
                if (lat !in -9_000_000..9_000_000) continue
                out.add(
                    Earth1to1.Place(
                        f[0], lon / 100000.0,
                        lat / 100000.0, pop,
                        f[4] == "1"
                    )
                )
            }
        }
        return out
    }
}
