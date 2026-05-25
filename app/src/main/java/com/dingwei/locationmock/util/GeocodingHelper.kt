package com.dingwei.locationmock.util

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SearchResult(
    val displayName: String,
    val latitude: Double,
    val longitude: Double
)

// Nominatim API 响应结构
private data class NominatimResult(
    @SerializedName("display_name") val displayName: String,
    @SerializedName("lat") val lat: String,
    @SerializedName("lon") val lon: String
)

object GeocodingHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    /**
     * 正向地理编码：地址 → 坐标
     */
    suspend fun search(query: String): List<SearchResult> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://nominatim.openstreetmap.org/search" +
                    "?q=$encoded" +
                    "&format=json" +
                    "&limit=5" +
                    "&accept-language=zh"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "LocationMockApp/1.0")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: return@withContext emptyList()

            val results: Array<NominatimResult> = gson.fromJson(body, Array<NominatimResult>::class.java)
            results.map { result ->
                SearchResult(
                    displayName = result.displayName,
                    latitude = result.lat.toDouble(),
                    longitude = result.lon.toDouble()
                )
            }.toList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * 反向地理编码：坐标 → 地址
     */
    suspend fun reverseGeocode(lat: Double, lng: Double): String = withContext(Dispatchers.IO) {
        try {
            val url = "https://nominatim.openstreetmap.org/reverse" +
                    "?lat=$lat&lon=$lng" +
                    "&format=json" +
                    "&accept-language=zh"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "LocationMockApp/1.0")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: return@withContext "未知位置"

            val result: NominatimResult = gson.fromJson(body, NominatimResult::class.java)
            result.displayName
        } catch (e: Exception) {
            "%.6f, %.6f".format(lat, lng)
        }
    }
}
