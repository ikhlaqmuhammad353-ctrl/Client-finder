package com.clientfinder.app.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ClientFinderApi {
    private val http = OkHttpClient.Builder()
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    fun findBusinesses(city: String, category: String): List<Business> {
        require(city.isNotBlank()) { "Enter a city to search." }
        val location = geocode(city)
        val query = overpassQuery(location, category)
        var lastFailure: IOException? = null
        OVERPASS_SERVERS.forEach { server ->
            try {
                post(server, query, "text/plain; charset=utf-8").use { response ->
                    if (response.code in 500..599 || response.code == 429) {
                        lastFailure = IOException("Overpass server returned HTTP ${response.code}.")
                        return@use
                    }
                    if (!response.isSuccessful) throw IOException("Overpass server returned HTTP ${response.code}.")
                    val body = response.body?.string() ?: throw IOException("Overpass returned an empty response.")
                    return parseBusinesses(body, category)
                }
            } catch (error: IOException) {
                lastFailure = error
            }
        }
        throw IOException(
            "Could not reach either Overpass server. Check your connection and retry. ${lastFailure?.message.orEmpty()}"
        )
    }

    fun generateText(apiKey: String, prompt: String): String {
        require(apiKey.isNotBlank()) { "Add your Gemini API key in Settings first." }
        val encodedKey = URLEncoder.encode(apiKey, Charsets.UTF_8.name())
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("temperature", 0.6))
        val request = Request.Builder()
            .url("$GEMINI_URL?key=$encodedKey")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        http.newCall(request).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(responseText).optJSONObject("error")?.optString("message") }
                    .getOrNull().orEmpty()
                throw IOException("Gemini request failed (HTTP ${response.code})${detail.takeIf(String::isNotBlank)?.let { ": $it" } ?: "."}")
            }
            val content = JSONObject(responseText)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IOException("Gemini returned no generated content.")
            return (0 until content.length())
                .mapNotNull { content.optJSONObject(it)?.takeUnless { part -> part.optBoolean("thought") }?.optString("text") }
                .joinToString("")
                .trim()
                .takeIf(String::isNotBlank)
                ?: throw IOException("Gemini returned an empty response.")
        }
    }

    private fun geocode(city: String): CityPoint {
        synchronized(NOMINATIM_LOCK) {
            val waitMs = 1_000L - (System.currentTimeMillis() - lastNominatimRequestAt)
            if (waitMs > 0) Thread.sleep(waitMs)
            lastNominatimRequestAt = System.currentTimeMillis()
        }
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q=${URLEncoder.encode(city, Charsets.UTF_8.name())}"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ClientFinder/1.0 (Android lead research app)")
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("City lookup failed (HTTP ${response.code}).")
            val items = JSONArray(response.body?.string().orEmpty())
            if (items.length() == 0) throw IOException("We couldn't find that city. Check the spelling and try again.")
            val first = items.getJSONObject(0)
            val centerLat = first.optDouble("lat", Double.NaN)
            val centerLon = first.optDouble("lon", Double.NaN)
            if (centerLat !in -90.0..90.0 || centerLon !in -180.0..180.0) {
                throw IOException("The city lookup did not include a usable map location.")
            }
            return CityPoint(centerLat, centerLon)
        }
    }

    private fun post(server: String, query: String, mediaType: String): okhttp3.Response {
        val request = Request.Builder()
            .url(server)
            .post(query.toRequestBody(mediaType.toMediaType()))
            .header("User-Agent", "ClientFinder/1.0 (Android lead research app)")
            .build()
        return http.newCall(request).execute()
    }

    internal fun overpassQuery(point: CityPoint, category: String): String {
        val tagFilters = CATEGORY_TAGS[category]
            ?: throw IllegalArgumentException("Choose a supported business category.")
        val around = "around:10000,${point.latitude},${point.longitude}"
        val clauses = tagFilters.map { (key, values) ->
            """nwr["$key"~"^(${values.joinToString("|")})$"]["name"]["website"!~"."]["contact:website"!~"."]($around);"""
        }
        return "[out:json][timeout:35];(${clauses.joinToString("")});out center 100;"
    }

    internal fun parseBusinesses(body: String, category: String): List<Business> {
        val elements = JSONObject(body).optJSONArray("elements") ?: return emptyList()
        return (0 until elements.length()).mapNotNull { index ->
            val element = elements.optJSONObject(index) ?: return@mapNotNull null
            val tags = element.optJSONObject("tags") ?: return@mapNotNull null
            if (tags.has("website") || tags.has("contact:website")) return@mapNotNull null
            val name = tags.optString("name").trim().takeIf(String::isNotBlank) ?: return@mapNotNull null
            val street = tags.optString("addr:street").trim()
            val house = tags.optString("addr:housenumber").trim()
            val city = tags.optString("addr:city").trim()
            val postcode = tags.optString("addr:postcode").trim()
            val streetAddress = listOf(house, street).filter(String::isNotBlank).joinToString(" ")
            val address = listOf(streetAddress, city, postcode)
                .filter(String::isNotBlank)
                .joinToString(", ")
                .ifBlank { "Address not listed in OpenStreetMap" }
            val phone = sequenceOf("phone", "contact:phone")
                .map { tags.optString(it).trim() }
                .firstOrNull(String::isNotBlank)
            val type = element.optString("type").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val id = element.optLong("id", -1).takeIf { it > 0 } ?: return@mapNotNull null
            Business(type, id, name, address, phone, category)
        }.distinctBy { it.osmType to it.osmId }
    }

    internal data class CityPoint(val latitude: Double, val longitude: Double)

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        const val GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
        val OVERPASS_SERVERS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter"
        )
        val NOMINATIM_LOCK = Any()
        var lastNominatimRequestAt = 0L
        val CATEGORY_TAGS = linkedMapOf(
            "Restaurants & cafes" to listOf("amenity" to listOf("restaurant", "cafe", "fast_food")),
            "Beauty & hair" to listOf("shop" to listOf("beauty", "hairdresser")),
            "Retail shops" to listOf("shop" to listOf("clothes", "shoes", "gift", "florist", "jewelry")),
            "Professional services" to listOf("office" to listOf("lawyer", "accountant", "estate_agent")),
            "Auto services" to listOf("shop" to listOf("car_repair", "car")),
            "Hotels & stays" to listOf("tourism" to listOf("hotel", "guest_house"))
        )
    }
}
