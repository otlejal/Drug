package com.example.hellocompose.triggers

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.UUID

/** Место для GPS-триггера: координаты и радиус. */
data class GeoPlace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int = 200,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

/** Локальное хранилище мест в filesDir/places.json. */
object GeoPlaceRepository {

    private const val FILE_NAME = "places.json"
    private val lock = Any()
    private lateinit var file: File

    @Volatile
    private var initialized = false

    private val _places = MutableStateFlow<List<GeoPlace>>(emptyList())
    val places: StateFlow<List<GeoPlace>> = _places.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            file = File(context.filesDir, FILE_NAME)
            _places.value = load()
            initialized = true
        }
    }

    fun reload(context: Context) {
        synchronized(lock) {
            file = File(context.filesDir, FILE_NAME)
            _places.value = load()
            initialized = true
        }
    }

    fun add(place: GeoPlace): GeoPlace {
        val clean = place.copy(
            name = place.name.trim().take(80).ifBlank { "Место" },
            radiusMeters = place.radiusMeters.coerceIn(50, 5000)
        )
        synchronized(lock) {
            _places.value = listOf(clean) + _places.value
            persist()
        }
        return clean
    }

    fun update(place: GeoPlace) {
        val clean = place.copy(
            name = place.name.trim().take(80).ifBlank { "Место" },
            radiusMeters = place.radiusMeters.coerceIn(50, 5000)
        )
        synchronized(lock) {
            _places.value = _places.value.map { if (it.id == clean.id) clean else it }
            persist()
        }
    }

    fun delete(id: String) {
        synchronized(lock) {
            _places.value = _places.value.filterNot { it.id == id }
            persist()
        }
    }

    private fun persist() {
        runCatching {
            val array = JSONArray()
            _places.value.forEach { place ->
                array.put(
                    JSONObject()
                        .put("id", place.id)
                        .put("name", place.name)
                        .put("latitude", place.latitude)
                        .put("longitude", place.longitude)
                        .put("radiusMeters", place.radiusMeters)
                        .put("enabled", place.enabled)
                        .put("createdAt", place.createdAt)
                )
            }
            file.writeText(array.toString())
        }.onFailure { Timber.e(it, "Cannot save geo places") }
    }

    private fun load(): List<GeoPlace> {
        if (!initialized || !file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    if (name.isBlank()) continue
                    add(
                        GeoPlace(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = name,
                            latitude = o.optDouble("latitude", 0.0),
                            longitude = o.optDouble("longitude", 0.0),
                            radiusMeters = o.optInt("radiusMeters", 200).coerceIn(50, 5000),
                            enabled = o.optBoolean("enabled", true),
                            createdAt = o.optLong("createdAt", 0L)
                        )
                    )
                }
            }
        }.onFailure { Timber.e(it, "Cannot load geo places") }.getOrDefault(emptyList())
    }
}
