package io.github.moseszz007.kokadrop.android.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import io.github.moseszz007.kokadrop.core.FileManifest
import io.github.moseszz007.kokadrop.core.IncomingSink
import io.github.moseszz007.kokadrop.core.OutgoingSource
import io.github.moseszz007.kokadrop.core.SinkHandle
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Хэндл файла в MediaStore: после записи нужно снять флаг IS_PENDING. */
class MediaStoreHandle(
	stream: OutputStream,
	displayPath: String,
	val uri: Uri
) : SinkHandle(stream, displayPath)

/**
 * Приёмник файлов на Android.
 *
 * Android 10+: MediaStore.Downloads с RELATIVE_PATH = Download/KokaDrop.
 * Файлы сразу видны в «Загрузках» и в файловых менеджерах, разрешения не нужны.
 * Android 8–9: прямая запись в общую папку Загрузки (WRITE_EXTERNAL_STORAGE).
 */
class AndroidIncomingSink(private val context: Context) : IncomingSink {

	override val locationLabel: String = "Загрузки/KokaDrop"

	override fun freeBytes(): Long = try {
		val stat = StatFs(Environment.getExternalStorageDirectory().absolutePath)
		stat.availableBytes
	} catch (_: Exception) {
		Long.MAX_VALUE
	}

	override fun create(relativePath: String, size: Long): SinkHandle {
		val safe = FileManifest.sanitize(relativePath)
			?: throw IOException("Некорректный путь: $relativePath")
		val segments = safe.split('/')
		val fileName = segments.last()
		val subDir = segments.dropLast(1).joinToString("/")

		return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
			val folder = if (subDir.isEmpty()) "Download/KokaDrop" else "Download/KokaDrop/$subDir"
			createViaMediaStore(fileName, folder, "Download/KokaDrop/$safe")
		} else {
			createLegacy(fileName, subDir, safe)
		}
	}

	private fun createViaMediaStore(fileName: String, folder: String, displayPath: String): SinkHandle {
		val resolver = context.contentResolver
		val values = ContentValues().apply {
			put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
			put(MediaStore.MediaColumns.MIME_TYPE, mimeType(fileName))
			put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
			put(MediaStore.MediaColumns.IS_PENDING, 1)
		}
		val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
		val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore отклонил запись")
		val raw = resolver.openOutputStream(uri, "w") ?: throw IOException("Нет доступа к потоку")
		return MediaStoreHandle(BufferedOutputStream(raw, 128 * 1024), displayPath, uri)
	}

	private fun createLegacy(fileName: String, subDir: String, displayPath: String): SinkHandle {
		@Suppress("DEPRECATION")
		val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
		val dir = if (subDir.isEmpty()) File(downloads, "KokaDrop") else File(downloads, "KokaDrop/$subDir")
		dir.mkdirs()
		val target = FileManifest.unique(File(dir, fileName))
		val stream = BufferedOutputStream(FileOutputStream(target), 128 * 1024)
		return SinkHandle(stream, target.absolutePath.ifEmpty { displayPath })
	}

	override fun complete(handle: SinkHandle) {
		try {
			handle.stream.flush()
			handle.stream.close()
		} catch (_: Exception) {
		}
		if (handle is MediaStoreHandle && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
			try {
				val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
				context.contentResolver.update(handle.uri, values, null, null)
			} catch (_: Exception) {
			}
		}
	}

	override fun discard(handle: SinkHandle) {
		try {
			handle.stream.close()
		} catch (_: Exception) {
		}
		try {
			if (handle is MediaStoreHandle) {
				context.contentResolver.delete(handle.uri, null, null)
			} else {
				File(handle.displayPath).delete()
			}
		} catch (_: Exception) {
		}
	}

	private fun mimeType(fileName: String): String {
		val extension = fileName.substringAfterLast('.', "").lowercase()
		if (extension.isEmpty()) return "application/octet-stream"
		return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
	}
}

/** Источник отправки из content:// (SAF, «Поделиться», выбор файлов). */
class UriSource(
	private val context: Context,
	private val uri: Uri,
	override val relativePath: String,
	override val size: Long
) : OutgoingSource {

	override val modified: Long = System.currentTimeMillis()

	override fun open(): InputStream =
		context.contentResolver.openInputStream(uri) ?: throw IOException("Не удалось открыть $uri")
}

object AndroidSources {

	fun fromUris(context: Context, uris: List<Uri>): List<OutgoingSource> {
		val result = ArrayList<OutgoingSource>()
		val used = HashSet<String>()
		for (uri in uris) {
			val name = queryName(context, uri) ?: "file_${System.currentTimeMillis()}"
			val unique = uniqueName(name, used)
			result.add(UriSource(context, uri, unique, querySize(context, uri)))
		}
		return result
	}

	private fun uniqueName(name: String, used: MutableSet<String>): String {
		var candidate = name
		var index = 1
		while (!used.add(candidate)) {
			val dot = name.lastIndexOf('.')
			candidate = if (dot > 0) {
				"${name.substring(0, dot)} ($index)${name.substring(dot)}"
			} else {
				"$name ($index)"
			}
			index++
		}
		return candidate
	}

	private fun queryName(context: Context, uri: Uri): String? = try {
		context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
			?.use { cursor ->
				if (cursor.moveToFirst()) cursor.getString(0) else null
			}
	} catch (_: Exception) {
		uri.lastPathSegment
	}

	private fun querySize(context: Context, uri: Uri): Long = try {
		val fromCursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
			?.use { cursor ->
				if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
			} ?: -1L
		if (fromCursor >= 0) {
			fromCursor
		} else {
			context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
				if (descriptor.length >= 0) descriptor.length else 0L
			} ?: 0L
		}
	} catch (_: Exception) {
		0L
	}
}
