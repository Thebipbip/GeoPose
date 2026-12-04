package fr.aurelien.geopose.data

import org.json.JSONArray
import org.json.JSONObject

/** Sérialisation JSON des caches (fichier local et sauvegardes). */
fun cachesToJson(caches: List<Cache>): String {
    val arr = JSONArray()
    caches.forEach { c ->
        arr.put(
            JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("description", c.description)
                put("lat", c.lat)
                put("lon", c.lon)
                c.accuracy?.let { put("accuracy", it.toDouble()) }
                put("createdAt", c.createdAt)
                put("imported", c.imported)
                put("type", c.type.name)
                put("hint", c.hint)
                c.size?.let { put("size", it.name) }
                c.difficulty?.let { put("difficulty", it.toDouble()) }
                c.terrain?.let { put("terrain", it.toDouble()) }
                put("status", c.status.name)
                put("photos", JSONArray(c.photos))
                put("gcCode", c.gcCode)
                put("owner", c.owner)
                put("ownerId", c.ownerId)
                put("placedBy", c.placedBy)
                put("attributes", JSONArray().apply {
                    c.attributes.forEach { a -> put(JSONObject().apply { put("id", a.id); put("yes", a.yes); put("text", a.fallback) }) }
                })
                put("visits", JSONArray().apply {
                    c.visits.forEach { v ->
                        put(JSONObject().apply {
                            put("id", v.id); put("date", v.date)
                            put("actions", JSONArray(v.actions.map { it.name }))
                            v.container?.let { put("container", it.name) }
                            v.logbook?.let { put("logbook", it.name) }
                            put("notes", v.notes)
                            put("photos", JSONArray(v.photos))
                        })
                    }
                })
                put("waypoints", JSONArray().apply {
                    c.waypoints.forEach { w ->
                        put(JSONObject().apply {
                            put("id", w.id); put("kind", w.kind.name); put("name", w.name); put("lat", w.lat); put("lon", w.lon)
                            w.accuracy?.let { put("accuracy", it.toDouble()) }
                        })
                    }
                })
            }
        )
    }
    return arr.toString(2)
}

fun cachesFromJson(text: String): List<Cache> {
    val arr = JSONArray(text)
    return (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val wps = o.optJSONArray("waypoints") ?: JSONArray()
        val photos = o.optJSONArray("photos") ?: JSONArray()
        Cache(
            id = o.getString("id"),
            name = o.getString("name"),
            description = o.optString("description", ""),
            lat = o.getDouble("lat"),
            lon = o.getDouble("lon"),
            accuracy = o.optDoubleOrNull("accuracy")?.toFloat(),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            imported = o.optBoolean("imported", false),
            type = enumOrNull<CacheType>(o.optString("type")) ?: CacheType.TRADITIONAL,
            hint = o.optString("hint", ""),
            size = enumOrNull<ContainerSize>(o.optString("size")),
            difficulty = o.optDoubleOrNull("difficulty")?.toFloat(),
            terrain = o.optDoubleOrNull("terrain")?.toFloat(),
            status = enumOrNull<CacheStatus>(o.optString("status")) ?: CacheStatus.PLACED,
            photos = (0 until photos.length()).map { photos.getString(it) },
            gcCode = o.optString("gcCode", ""),
            owner = o.optString("owner", ""),
            ownerId = o.optString("ownerId", ""),
            placedBy = o.optString("placedBy", ""),
            attributes = (o.optJSONArray("attributes") ?: JSONArray()).let { arr ->
                (0 until arr.length()).map { k ->
                    val a = arr.getJSONObject(k)
                    CacheAttribute(a.getInt("id"), a.optBoolean("yes", true), a.optString("text", ""))
                }
            },
            visits = (o.optJSONArray("visits") ?: JSONArray()).let { arr ->
                (0 until arr.length()).map { k ->
                    val v = arr.getJSONObject(k)
                    val acts = v.optJSONArray("actions") ?: JSONArray()
                    val vp = v.optJSONArray("photos") ?: JSONArray()
                    Visit(
                        id = v.getString("id"),
                        date = v.optLong("date", System.currentTimeMillis()),
                        actions = (0 until acts.length()).mapNotNull { enumOrNull<VisitAction>(acts.getString(it)) }.toSet(),
                        container = enumOrNull<ContainerState>(v.optString("container")),
                        logbook = enumOrNull<LogbookState>(v.optString("logbook")),
                        notes = v.optString("notes", ""),
                        photos = (0 until vp.length()).map { vp.getString(it) },
                    )
                }
            },
            waypoints = (0 until wps.length()).map { j ->
                val w = wps.getJSONObject(j)
                Waypoint(
                    id = w.getString("id"),
                    kind = enumOrNull<WaypointKind>(w.optString("kind")) ?: WaypointKind.STAGE,
                    name = w.getString("name"),
                    lat = w.getDouble("lat"),
                    lon = w.getDouble("lon"),
                    accuracy = w.optDoubleOrNull("accuracy")?.toFloat(),
                )
            },
        )
    }
}

private fun JSONObject.optDoubleOrNull(key: String): Double? = if (has(key) && !isNull(key)) getDouble(key) else null

private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? = enumValues<E>().firstOrNull { it.name == name }
