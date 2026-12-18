package com.djmasterstudio.audio

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File

data class PhoneAudioTrack(
    val id: Long,
    val title: String,
    val folderName: String,
    val durationSec: Double,
    val uri: Uri
)

data class MusicFolder(
    val name: String,
    val tracks: List<PhoneAudioTrack>
)

object MusicFolderScanner {

    fun scanFolders(context: Context): List<MusicFolder> {
        val grouped = linkedMapOf<String, MutableList<PhoneAudioTrack>>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.DURATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            } else {
                add(MediaStore.Audio.Media.DATA)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf("3000")
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val folderCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else {
                    cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol)
                    val rawTitle = cursor.getString(titleCol)
                    val title = when {
                        !displayName.isNullOrBlank() -> displayName.substringBeforeLast('.')
                        !rawTitle.isNullOrBlank() -> rawTitle
                        else -> "Track $id"
                    }
                    val durationSec = cursor.getLong(durCol) / 1000.0
                    val rawFolder = cursor.getString(folderCol)
                    val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rawFolder?.takeIf { it.isNotBlank() } ?: "Music"
                    } else {
                        rawFolder?.let { File(it).parentFile?.name }?.takeIf { it.isNotBlank() } ?: "Music"
                    }
                    val uri = ContentUris.withAppendedId(collection, id)
                    grouped.getOrPut(folder) { mutableListOf() }.add(
                        PhoneAudioTrack(
                            id = id,
                            title = title,
                            folderName = folder,
                            durationSec = durationSec,
                            uri = uri
                        )
                    )
                }
            }
        }

        return grouped.entries
            .sortedByDescending { it.value.size }
            .map { (name, list) -> MusicFolder(name = name, tracks = list) }
    }
}