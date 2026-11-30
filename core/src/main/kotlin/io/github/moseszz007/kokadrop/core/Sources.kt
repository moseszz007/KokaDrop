package io.github.moseszz007.kokadrop.core

/**
 * Источник отправки. Абстракция нужна, чтобы Windows отдавал обычные файлы,
 * а Android — потоки из SAF (content://), не копируя их во временную папку.
 */
interface OutgoingSource {
	val relativePath: String
	val size: Long
	val modified: Long
	fun open(): java.io.InputStream
}

/** Файл на диске (Windows и внутреннее хранилище Android). */
class FileSource(private val file: java.io.File, override val relativePath: String) : OutgoingSource {
	override val size: Long get() = file.length()
	override val modified: Long get() = file.lastModified()
	override fun open(): java.io.InputStream =
		java.io.BufferedInputStream(java.io.FileInputStream(file), 128 * 1024)
}

/**
 * Приёмник файлов. Windows пишет в папку, Android — в MediaStore (Download/KokaDrop).
 * Пути уже проверены на безопасность, но приёмник сам решает, как разрешить конфликт имён.
 */
interface IncomingSink {
	val locationLabel: String
	fun freeBytes(): Long
	fun create(relativePath: String, size: Long): SinkHandle
	fun complete(handle: SinkHandle)
	fun discard(handle: SinkHandle)
}

open class SinkHandle(val stream: java.io.OutputStream, val displayPath: String)

/** Раскрытие путей в список источников с сохранением структуры каталогов. */
object Sources {

	fun fromPaths(paths: List<java.io.File>): List<OutgoingSource> {
		val result = ArrayList<OutgoingSource>()
		val visited = HashSet<String>()
		for (path in paths) {
			when {
				path.isDirectory -> collect(path, path.name, result, visited, 0)
				path.isFile -> result.add(FileSource(path, path.name))
			}
		}
		return result
	}

	/** Список всех файлов каталога с относительными путями вида `Папка/подпапка/файл`. */
	fun listFiles(root: java.io.File): List<java.io.File> {
		val result = ArrayList<java.io.File>()
		val visited = HashSet<String>()
		walk(root, result, visited, 0)
		return result
	}

	private fun collect(
		dir: java.io.File,
		prefix: String,
		out: MutableList<OutgoingSource>,
		visited: MutableSet<String>,
		depth: Int
	) {
		if (depth > 32) return
		val key = try {
			dir.canonicalPath
		} catch (_: Exception) {
			dir.absolutePath
		}
		if (!visited.add(key)) return

		val children = dir.listFiles() ?: return
		children.sortBy { it.name.lowercase() }
		for (child in children) {
			val relative = "$prefix/${child.name}"
			when {
				child.isDirectory -> collect(child, relative, out, visited, depth + 1)
				child.isFile -> out.add(FileSource(child, relative))
			}
		}
	}

	private fun walk(dir: java.io.File, out: MutableList<java.io.File>, visited: MutableSet<String>, depth: Int) {
		if (depth > 32) return
		val key = try {
			dir.canonicalPath
		} catch (_: Exception) {
			dir.absolutePath
		}
		if (!visited.add(key)) return
		val children = dir.listFiles() ?: return
		for (child in children) {
			if (child.isDirectory) walk(child, out, visited, depth + 1) else if (child.isFile) out.add(child)
		}
	}
}

/** Проверка и нормализация относительных путей (защита от `..` и абсолютных путей). */
object FileManifest {

	fun sanitize(relativePath: String): String? {
		val unified = relativePath.replace('\\', '/')
		if (unified.isBlank() || unified.length > 1024) return null
		if (unified.contains(':') || unified.startsWith("/")) return null
		val parts = unified.split('/')
		if (parts.isEmpty()) return null
		for (part in parts) {
			if (part.isEmpty() || part == "." || part == "..") return null
		}
		return parts.joinToString("/")
	}

	/** Подобрать свободное имя: `photo.jpg` -> `photo (1).jpg`. */
	fun unique(target: java.io.File): java.io.File {
		if (!target.exists()) return target
		val parent = target.parentFile ?: return target
		val name = target.name
		val dot = name.lastIndexOf('.')
		val base = if (dot > 0) name.substring(0, dot) else name
		val ext = if (dot > 0) name.substring(dot) else ""
		var index = 1
		while (index < 10_000) {
			val candidate = java.io.File(parent, "$base ($index)$ext")
			if (!candidate.exists()) return candidate
			index++
		}
		return java.io.File(parent, "$base-${System.currentTimeMillis()}$ext")
	}
}

/** Приёмник для обычной папки: используется на Windows. */
class FileIncomingSink(private val root: java.io.File) : IncomingSink {

	override val locationLabel: String get() = root.absolutePath

	override fun freeBytes(): Long = try {
		root.usableSpace
	} catch (_: Exception) {
		Long.MAX_VALUE
	}

	override fun create(relativePath: String, size: Long): SinkHandle {
		val safe = FileManifest.sanitize(relativePath)
			?: throw java.io.IOException("Небезопасный путь: $relativePath")
		val target = FileManifest.unique(java.io.File(root, safe))
		target.parentFile?.mkdirs()
		val stream = java.io.BufferedOutputStream(java.io.FileOutputStream(target), 128 * 1024)
		return SinkHandle(stream, target.absolutePath)
	}

	override fun complete(handle: SinkHandle) {
		try {
			handle.stream.flush()
			handle.stream.close()
		} catch (_: Exception) {
		}
	}

	override fun discard(handle: SinkHandle) {
		try {
			handle.stream.close()
		} catch (_: Exception) {
		}
		try {
			java.io.File(handle.displayPath).delete()
		} catch (_: Exception) {
		}
	}
}
