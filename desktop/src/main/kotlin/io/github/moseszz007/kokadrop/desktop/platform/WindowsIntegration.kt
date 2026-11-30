package io.github.moseszz007.kokadrop.desktop.platform

import io.github.moseszz007.kokadrop.core.KokaLog
import java.io.File

/**
 * Автозапуск при входе в Windows: ключ HKCU\...\Run.
 * Права администратора не нужны, значение пишется в профиль пользователя.
 */
object Autostart {
	private const val RUN_KEY = """HKCU\Software\Microsoft\Windows\CurrentVersion\Run"""
	private const val VALUE_NAME = "KokaDrop"

	fun isEnabled(): Boolean = try {
		val process = ProcessBuilder("reg", "query", RUN_KEY, "/v", VALUE_NAME)
			.redirectErrorStream(true)
			.start()
		val output = process.inputStream.bufferedReader().readText()
		process.waitFor()
		output.contains(VALUE_NAME)
	} catch (_: Exception) {
		false
	}

	fun setEnabled(enabled: Boolean) {
		try {
			if (enabled) {
				val command = launcherCommand("--minimized") ?: return
				ProcessBuilder("reg", "add", RUN_KEY, "/v", VALUE_NAME, "/t", "REG_SZ", "/d", command, "/f")
					.redirectErrorStream(true)
					.start()
					.waitFor()
				KokaLog.d("autostart", "Автозапуск включён")
			} else {
				ProcessBuilder("reg", "delete", RUN_KEY, "/v", VALUE_NAME, "/f")
					.redirectErrorStream(true)
					.start()
					.waitFor()
				KokaLog.d("autostart", "Автозапуск выключен")
			}
		} catch (e: Exception) {
			KokaLog.e("autostart", "Не удалось изменить автозапуск", e)
		}
	}

	/** Команда запуска текущей сборки: javaw + classpath (или упакованный exe). */
	internal fun launcherCommand(suffix: String): String? {
		val javaHome = System.getProperty("java.home") ?: return null
		val javaw = File(javaHome, "bin/javaw.exe")
		val executable = if (javaw.exists()) javaw.absolutePath else File(javaHome, "bin/java.exe").absolutePath
		val classPath = System.getProperty("java.class.path") ?: return null
		return "\"$executable\" -Xmx512m -cp \"$classPath\" io.github.moseszz007.kokadrop.desktop.MainKt $suffix"
	}
}

/**
 * Пункт «Отправить → KokaDrop» в контекстном меню Проводника.
 * Кладём ярлык в %APPDATA%\Microsoft\Windows\SendTo: Проводник сам дописывает
 * выбранные файлы в аргументы ярлыка.
 */
object SendToIntegration {
	private const val LINK_NAME = "KokaDrop.lnk"

	private fun sendToFolder(): File? {
		val appData = System.getenv("APPDATA") ?: return null
		val dir = File(appData, "Microsoft\\Windows\\SendTo")
		return if (dir.isDirectory) dir else null
	}

	fun isInstalled(): Boolean {
		val dir = sendToFolder() ?: return false
		return File(dir, LINK_NAME).exists()
	}

	fun install(): Boolean {
		val dir = sendToFolder() ?: return false
		val javaHome = System.getProperty("java.home") ?: return false
		val javaw = File(javaHome, "bin/javaw.exe")
		val executable = if (javaw.exists()) javaw.absolutePath else File(javaHome, "bin/java.exe").absolutePath
		val classPath = System.getProperty("java.class.path") ?: return false
		val arguments = "-Xmx512m -cp \"$classPath\" io.github.moseszz007.kokadrop.desktop.MainKt --send"
		val link = File(dir, LINK_NAME)

		val script = buildString {
			appendLine("${'$'}ws = New-Object -ComObject WScript.Shell")
			appendLine("${'$'}s = ${'$'}ws.CreateShortcut('${ps(link.absolutePath)}')")
			appendLine("${'$'}s.TargetPath = '${ps(executable)}'")
			appendLine("${'$'}s.Arguments = '${ps(arguments)}'")
			appendLine("${'$'}s.WorkingDirectory = '${ps(System.getProperty("user.home"))}'")
			appendLine("${'$'}s.IconLocation = '${ps(executable)},0'")
			appendLine("${'$'}s.Save()")
		}

		return try {
			val scriptFile = File(System.getProperty("java.io.tmpdir"), "kokadrop-sendto.ps1")
			// BOM обязателен: PowerShell 5.1 иначе читает файл в системной кодировке
			// и ломает кириллицу в путях.
			scriptFile.writeText("\uFEFF$script", Charsets.UTF_8)
			val process = ProcessBuilder(
				"powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", scriptFile.absolutePath
			).redirectErrorStream(true).start()
			val output = process.inputStream.bufferedReader().readText()
			val code = process.waitFor()
			scriptFile.delete()
			if (code != 0) {
				KokaLog.e("sendto", "PowerShell вернул $code: $output")
			}
			link.exists()
		} catch (e: Exception) {
			KokaLog.e("sendto", "Не удалось создать ярлык SendTo", e)
			false
		}
	}

	fun remove(): Boolean {
		val dir = sendToFolder() ?: return false
		return try {
			File(dir, LINK_NAME).delete()
		} catch (_: Exception) {
			false
		}
	}

	private fun ps(value: String?): String = (value ?: "").replace("'", "''")
}
