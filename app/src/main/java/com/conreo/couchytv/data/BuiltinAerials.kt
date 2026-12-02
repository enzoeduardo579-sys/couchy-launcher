package com.conreo.couchytv.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Built-in aerial-videos wallpaper source — the video manifests ship WITH the
 * launcher, so no companion app or plugin needs to be installed or configured.
 * Nature-only subset of the bundled 1080p H.264 video manifests. Urban scenes
 * and abstract artwork are filtered before they can appear in the catalog.
 */
object BuiltinAerials {

    /** Source filter values (config.builtinSource). */
    val SOURCES = listOf("", "A", "Z", "C1", "C2") // "" = all

    private val catalogJson = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Entry(val t: String = "", val u: String, val s: String = "A")

    private val excludedSceneTerms = listOf(
        "new york", "dubai", "hong kong", "san francisco", "los angeles", "london",
        "miami", "brickell", "las vegas", "lasvegas", "northstrip", "portland", "sanfrancisco",
        "castro", "austin",
        "city", "skyline", "urban", "overpass", "airport", "midtown", "ferry building",
        "transportation hub", "opera house", "florence", "golden gate", "bay bridge",
        "creek harbor", "great wall", "castle", "east asia", "china night", "china silhouette",
        "europe night", "geometric waterfall",
        "color on parade", "jack formatics", "fisk train", "elastic gradients", "waking light",
        "sunset gaze", "skymelt", "dancing at dawn", "north symmetry", "north spaces",
        "north layering", "north expansion", "light leaks", "abstract", "digital art",
        "fractal", "bonfire", "fireplace", "cozy evening fire", "sparks rising",
    )

    private fun isNatureScene(entry: Entry): Boolean {
        val searchable = "${entry.t} ${entry.u.substringAfterLast('/')}"
            .lowercase()
            .replace('_', ' ')
            .replace('-', ' ')
        if (excludedSceneTerms.any(searchable::contains)) return false
        return "night" !in searchable || "night sky" in searchable
    }

    // source-key -> video URI
    @Volatile
    private var cache: List<Pair<String, String>>? = null

    private fun loadAll(context: Context): List<Pair<String, String>> {
        cache?.let { return it }
        val list = runCatching {
            val json = context.assets.open("aerials.json")
                .bufferedReader().use { it.readText() }
            catalogJson.decodeFromString<List<Entry>>(json)
                .filter(::isNatureScene)
                .map { it.s to it.u }
        }.getOrDefault(emptyList())
        cache = list
        return list
    }

    /** Video URIs for a collection. [sourceIndex] indexes SOURCES; 0 = every collection. */
    fun load(context: Context, sourceIndex: Int = 0): List<String> {
        val key = SOURCES.getOrElse(sourceIndex) { "" }
        val all = loadAll(context)
        return if (key.isEmpty()) all.map { it.second }
        else all.filter { it.first == key }.map { it.second }
    }
}
