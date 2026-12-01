package io.github.moseszz007.kokadrop.desktop.platform

import io.github.moseszz007.kokadrop.core.KokaLog
import java.io.File
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Один экземпляр KokaDrop на пользователя.
 *
 * Первый процесс слушает loopback и принимает пути файлов от последующих запусков
 * (двойной клик по ярлыку, «Отправить → KokaDrop»). Второй процесс просто передаёт
 * пути и выходит, поэтому не появляется второй трей и второй deviceId.
 */
object SingleInstance {
	private const val PORT = 47830
	private const val MAGIC = "KOKADROP/1"

	/** @return true, если файлы переданы уже работающему экземпляру. */
	fun tryForward(paths: List<File>): Boolean = try {
		Socket(InetAddress.getLoopbackAddress(), PORT).use { socket ->
			PrintWriter(socket.getOutputStream(), true, Charsets.UTF_8).use { out ->
				out.println(MAGIC)
				paths.forEach { out.println(it.absolutePath) }
			}
		}
		true
	} catch (_: Exception) {
		false
	}

	/** Запуск сервера приёма путей. Вызывается только первым экземпляром. */
	fun startServer(onFiles: (List<File>) -> Unit) {
		val server = try {
			ServerSocket(PORT, 8, InetAddress.getLoopbackAddress())
		} catch (e: Exception) {
			KokaLog.e("single", "Не удалось занять порт $PORT", e)
			return
		}
		thread(name = "KokaDrop-single", isDaemon = true) {
			while (true) {
				try {
					server.accept().use { client ->
						val lines = client.getInputStream().bufferedReader().readLines()
						if (lines.firstOrNull() != MAGIC) return@use
						onFiles(lines.drop(1).map { File(it) }.filter { it.exists() })
					}
				} catch (e: Exception) {
					KokaLog.e("single", "Ошибка приёма путей", e)
				}
			}
		}
	}
}
