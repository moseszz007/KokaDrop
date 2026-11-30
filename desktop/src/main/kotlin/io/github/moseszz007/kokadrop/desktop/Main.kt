package io.github.moseszz007.kokadrop.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.moseszz007.kokadrop.desktop.platform.TrayController
import io.github.moseszz007.kokadrop.desktop.platform.attachDropTarget
import io.github.moseszz007.kokadrop.desktop.ui.KokaApp
import io.github.moseszz007.kokadrop.desktop.ui.PuckView
import java.awt.Dimension
import java.io.File

/**
 * Точка входа Windows-клиента KokaDrop.
 *
 * Аргументы:
 *   --minimized   запуск сразу в трей (используется автозапуском);
 *   --send <...>  файлы из контекстного меню «Отправить» Проводника.
 */
fun main(args: Array<String>) {
	val options = LaunchOptions.parse(args)
	val model = AppViewModel(options)
	model.start()
	Runtime.getRuntime().addShutdownHook(Thread { model.dispose() })

	application {
		var visible by remember { mutableStateOf(!options.hidden || options.sendPaths.isNotEmpty()) }
		val windowState = rememberWindowState(width = 440.dp, height = 720.dp)
		val settings by model.device.settings.collectAsState()

		LaunchedEffect(Unit) {
			TrayController.install(
				onOpen = { visible = true },
				onSend = { model.pickAndSend() },
				onQuit = { exitApplication() },
				status = { model.trayTooltip() }
			)
		}

		Window(
			onCloseRequest = { visible = false },
			state = windowState,
			visible = visible,
			title = "KokaDrop"
		) {
			window.minimumSize = Dimension(380, 540)
			LaunchedEffect(Unit) {
				window.contentPane.attachDropTarget(
					onHover = { model.setDragOver(it) },
					onDrop = { files -> model.sendFiles(files) }
				)
			}
			KokaApp(model)
		}

		if (settings.showPuck) {
			Window(
				onCloseRequest = {},
				state = rememberWindowState(
					position = WindowPosition(Alignment.BottomEnd),
					size = DpSize(92.dp, 92.dp)
				),
				visible = true,
				undecorated = true,
				transparent = true,
				resizable = false,
				alwaysOnTop = true,
				title = "KokaDrop"
			) {
				window.background = java.awt.Color(0, 0, 0, 0)
				LaunchedEffect(Unit) {
					window.contentPane.attachDropTarget(
						onHover = { model.setDragOver(it) },
						onDrop = { files -> model.sendFiles(files) }
					)
				}
				PuckView(model)
			}
		}
	}
}

/** Разбор аргументов командной строки. */
data class LaunchOptions(
	val hidden: Boolean,
	val sendPaths: List<File>
) {
	companion object {
		fun parse(args: Array<String>): LaunchOptions {
			var hidden = false
			val paths = ArrayList<File>()
			var collecting = false
			for (arg in args) {
				when {
					arg == "--minimized" || arg == "--hidden" -> hidden = true
					arg == "--send" -> collecting = true
					collecting && !arg.startsWith("--") -> paths.add(File(arg))
				}
			}
			return LaunchOptions(hidden, paths.filter { it.exists() })
		}
	}
}
