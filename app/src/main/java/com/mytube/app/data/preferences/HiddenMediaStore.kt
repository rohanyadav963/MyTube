package com.mytube.app.data.preferences

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists hidden media canonical file paths inside SharedPreferences.
 * Hiding NEVER deletes, moves, renames, or modifies the original file.
 */
class HiddenMediaStore(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getHiddenPaths(): Set<String> {
        return prefs.getStringSet(KEY_HIDDEN_PATHS, emptySet())?.toSet() ?: emptySet()
    }

    fun isHidden(filePath: String): Boolean {
        return getHiddenPaths().contains(filePath)
    }

    fun hide(filePath: String) {
        val updated = getHiddenPaths().toMutableSet()
        updated.add(filePath)
        prefs.edit().putStringSet(KEY_HIDDEN_PATHS, updated).apply()
    }

    fun unhide(filePath: String) {
        val updated = getHiddenPaths().toMutableSet()
        updated.remove(filePath)
        prefs.edit().putStringSet(KEY_HIDDEN_PATHS, updated).apply()
    }

    fun removeIfDeleted(existingPath: String) {
        unhide(existingPath)
    }

    companion object {
        private const val PREFS_NAME = "mytube_hidden_media"
        private const val KEY_HIDDEN_PATHS = "hidden_paths"
    }
}
