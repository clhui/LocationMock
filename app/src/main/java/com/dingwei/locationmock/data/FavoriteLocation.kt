package com.dingwei.locationmock.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "favorites")

data class FavoriteLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long = System.currentTimeMillis()
)

class LocationRepository(private val context: Context) {

    private val gson = Gson()
    private val key = stringPreferencesKey("favorite_locations")

    val favorites: Flow<List<FavoriteLocation>> = context.dataStore.data.map { prefs ->
        val json = prefs[key] ?: "[]"
        val type = object : TypeToken<List<FavoriteLocation>>() {}.type
        try {
            gson.fromJson<List<FavoriteLocation>>(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun addFavorite(location: FavoriteLocation) {
        context.dataStore.edit { prefs ->
            val current = getCurrentList(prefs)
            val updated = current.toMutableList()
            // 去重
            updated.removeAll { it.latitude == location.latitude && it.longitude == location.longitude }
            updated.add(0, location)
            prefs[key] = gson.toJson(updated.take(20)) // 最多保存 20 个
        }
    }

    suspend fun removeFavorite(location: FavoriteLocation) {
        context.dataStore.edit { prefs ->
            val current = getCurrentList(prefs)
            val updated = current.filter {
                !(it.latitude == location.latitude && it.longitude == location.longitude)
            }
            prefs[key] = gson.toJson(updated)
        }
    }

    private fun getCurrentList(prefs: Preferences): List<FavoriteLocation> {
        val json = prefs[key] ?: "[]"
        val type = object : TypeToken<List<FavoriteLocation>>() {}.type
        return try {
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
}
