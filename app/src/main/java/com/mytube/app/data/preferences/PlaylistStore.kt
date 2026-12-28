package com.mytube.app.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.mytube.app.data.model.MediaType
import com.mytube.app.data.model.Playlist
import com.mytube.app.data.model.PlaylistMediaRef
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Persists custom user playlists as JSON inside SharedPreferences.
 * Stores lightweight references (path + type + fallback title), NEVER duplicating media files.
 */
class PlaylistStore(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadPlaylists(): List<Playlist> {
        val raw = prefs.getString(KEY_PLAYLISTS_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val createdAt = obj.optLong("createdAtMs", System.currentTimeMillis())
                    val updatedAt = obj.optLong("updatedAtMs", createdAt)
                    val itemsArray = obj.optJSONArray("items") ?: JSONArray()
                    val items = buildList {
                        for (j in 0 until itemsArray.length()) {
                            val itemObj = itemsArray.optJSONObject(j) ?: continue
                            val path = itemObj.optString("mediaPath").takeIf { it.isNotBlank() }
                                ?: continue
                            val type = when (itemObj.optString("mediaType")) {
                                MediaType.AUDIO.name -> MediaType.AUDIO
                                else -> MediaType.VIDEO
                            }
                            val fallbackTitle = itemObj.optString("fallbackTitle", "")
                            add(
                                PlaylistMediaRef(
                                    mediaPath = path,
                                    mediaType = type,
                                    fallbackTitle = fallbackTitle
                                )
                            )
                        }
                    }
                    add(
                        Playlist(
                            id = id,
                            name = name,
                            items = items,
                            createdAtMs = createdAt,
                            updatedAtMs = updatedAt
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePlaylists(playlists: List<Playlist>) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val itemsArray = JSONArray()
            playlist.items.forEach { ref ->
                itemsArray.put(
                    JSONObject().apply {
                        put("mediaPath", ref.mediaPath)
                        put("mediaType", ref.mediaType.name)
                        put("fallbackTitle", ref.fallbackTitle)
                    }
                )
            }
            array.put(
                JSONObject().apply {
                    put("id", playlist.id)
                    put("name", playlist.name)
                    put("createdAtMs", playlist.createdAtMs)
                    put("updatedAtMs", playlist.updatedAtMs)
                    put("items", itemsArray)
                }
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS_JSON, array.toString()).apply()
    }

    fun createPlaylist(name: String): Playlist {
        val now = System.currentTimeMillis()
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            items = emptyList(),
            createdAtMs = now,
            updatedAtMs = now
        )
        savePlaylists(listOf(playlist) + loadPlaylists())
        return playlist
    }

    fun renamePlaylist(playlistId: String, newName: String): List<Playlist> {
        val trimmed = newName.trim()
        val updated = loadPlaylists().map { playlist ->
            if (playlist.id == playlistId && trimmed.isNotEmpty()) {
                playlist.copy(name = trimmed, updatedAtMs = System.currentTimeMillis())
            } else {
                playlist
            }
        }
        savePlaylists(updated)
        return updated
    }

    fun deletePlaylist(playlistId: String): List<Playlist> {
        val updated = loadPlaylists().filterNot { it.id == playlistId }
        savePlaylists(updated)
        return updated
    }

    fun updateMembership(
        ref: PlaylistMediaRef,
        selectedPlaylistIds: Set<String>
    ): List<Playlist> {
        val now = System.currentTimeMillis()
        val updated = loadPlaylists().map { playlist ->
            val contains = playlist.items.any { it.mediaPath == ref.mediaPath }
            val shouldContain = playlist.id in selectedPlaylistIds
            when {
                shouldContain && !contains -> playlist.copy(
                    items = playlist.items + ref,
                    updatedAtMs = now
                )
                !shouldContain && contains -> playlist.copy(
                    items = playlist.items.filterNot { it.mediaPath == ref.mediaPath },
                    updatedAtMs = now
                )
                else -> playlist
            }
        }
        savePlaylists(updated)
        return updated
    }

    fun removeItemFromPlaylist(playlistId: String, mediaPath: String): List<Playlist> {
        val updated = loadPlaylists().map { playlist ->
            if (playlist.id == playlistId) {
                playlist.copy(
                    items = playlist.items.filterNot { it.mediaPath == mediaPath },
                    updatedAtMs = System.currentTimeMillis()
                )
            } else {
                playlist
            }
        }
        savePlaylists(updated)
        return updated
    }

    companion object {
        private const val PREFS_NAME = "mytube_playlists"
        private const val KEY_PLAYLISTS_JSON = "playlists_json"
    }
}
