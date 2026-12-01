package io.github.moseszz007.kokadrop.desktop.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import java.io.File

/**
 * Шрифт интерфейса — Onest (SIL OFL 1.1), лежит в ресурсах приложения.
 *
 * Onest — современный кириллический UI-шрифт: крупный x-height, спокойные
 * пропорции, полная поддержка русского. На 11–13 px читается лучше системного
 * Segoe UI. Если ресурс недоступен, откатываемся на Segoe UI, затем на шрифт
 * по умолчанию.
 */
object KokaFonts {

	private val fontCache: File = File(
		System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"),
		"KokaDrop\\fonts"
	)

	private val bundled = listOf(
		"fonts/Onest-Regular.ttf" to FontWeight.Normal,
		"fonts/Onest-Medium.ttf" to FontWeight.Medium,
		"fonts/Onest-SemiBold.ttf" to FontWeight.SemiBold,
		"fonts/Onest-Bold.ttf" to FontWeight.Bold
	)

	val family: FontFamily = loadBundled() ?: loadSystem() ?: FontFamily.Default

	private fun loadBundled(): FontFamily? = try {
		val fonts = bundled.map { (resource, weight) ->
			val file = extract(resource) ?: return null
			Font(file, weight)
		}
		FontFamily(fonts)
	} catch (_: Exception) {
		null
	}

	/** Шрифты из jar распаковываются в кэш: Skia умеет читать только файл целиком. */
	private fun extract(resource: String): File? {
		val name = resource.substringAfterLast('/')
		val target = File(fontCache, name)
		if (target.length() > 0) return target

		val stream = KokaFonts::class.java.classLoader.getResourceAsStream(resource) ?: return null
		val temp = File(fontCache, "$name.tmp")
		fontCache.mkdirs()
		stream.use { input ->
			temp.outputStream().use { output -> input.copyTo(output) }
		}
		if (temp.length() == 0L) return null
		if (target.exists()) target.delete()
		return if (temp.renameTo(target)) target else temp
	}

	private fun loadSystem(): FontFamily? {
		val dir = File(System.getenv("WINDIR") ?: "C:\\Windows", "Fonts")
		val regular = File(dir, "segoeui.ttf")
		if (!regular.exists()) return null
		val semibold = File(dir, "segoeuisb.ttf").takeIf { it.exists() } ?: regular
		val bold = File(dir, "segoeuib.ttf").takeIf { it.exists() } ?: regular
		return try {
			FontFamily(
				Font(regular, FontWeight.Normal),
				Font(semibold, FontWeight.Medium),
				Font(semibold, FontWeight.SemiBold),
				Font(bold, FontWeight.Bold)
			)
		} catch (_: Exception) {
			null
		}
	}
}
