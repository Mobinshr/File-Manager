package com.mobin.filemanager

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

internal data class PersistedTreeGrant(
    val uri: String,
    val canRead: Boolean,
    val canWrite: Boolean
)

internal fun hasRequiredPersistedTreeGrant(
    uri: String,
    grants: Collection<PersistedTreeGrant>
): Boolean = grants.any {
    it.uri == uri && it.canRead && it.canWrite
}

/**
 * Restores a previously selected SAF tree only when its persisted read/write grant is valid.
 * A revoked or unavailable root is removed from preferences so the UI can request it again.
 */
internal fun restorePersistedRootFolder(
    context: Context,
    preferences: android.content.SharedPreferences
): DocumentFile? {
    val rawUri = preferences.getString("root_uri", null) ?: return null
    val uri = runCatching { Uri.parse(rawUri) }.getOrNull()
    if (uri == null) {
        preferences.edit().remove("root_uri").apply()
        return null
    }

    val grants = runCatching {
        context.contentResolver.persistedUriPermissions.map {
            PersistedTreeGrant(it.uri.toString(), it.isReadPermission, it.isWritePermission)
        }
    }.getOrDefault(emptyList())

    if (!hasRequiredPersistedTreeGrant(uri.toString(), grants)) {
        preferences.edit().remove("root_uri").apply()
        return null
    }

    val root = runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()
    val usable = root?.let { folder ->
        runCatching { folder.exists() && folder.canRead() && folder.canWrite() }.getOrDefault(false)
    } ?: false
    if (!usable) {
        preferences.edit().remove("root_uri").apply()
        return null
    }
    return root
}
