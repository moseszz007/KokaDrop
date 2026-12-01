package io.github.moseszz007.kokadrop.desktop.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import java.io.File

/**
 * Шрифт интерфейса: Segoe UI из системной папки Windows.
 *
 * Свой файл в репозиторий не тащим — на Windows 10/11 Segoe UI есть всегда,
 * а если его вдруг нет, спокойно откатываемся на системный шрифт по умолчанию.
 */
object KokaFonts {

	private val fontsDir = File(System.getenv("WINDIR") ?: "C:\\Windows", "Fonts")

	val family: FontFamily = buildFamily()

	private fun buildFamily(): FontFamily {
		val regular = File(fontsDir, "segoeui.ttf")
		if (!regular.exists()) return FontFamily.Default
		val semibold = pick("segoeuisb.ttf", regular)
		val bold = pick("segoeuib.ttf", regular)
		return try {
			FontFamily(
				Font(regular, FontWeight.Normal),
				Font(semibold, FontWeight.Medium),
				Font(semibold, FontWeight.SemiBold),
				Font(bold, FontWeight.Bold)
			)
		} catch (_: Exception) {
			FontFamily.Default
		}
	}

	private fun pick(name: String, fallback: File): File {
		val candidate = File(fontsDir, name)
		return if (candidate.exists()) candidate else fallback
	}
}
