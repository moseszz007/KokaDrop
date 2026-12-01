package io.github.moseszz007.kokadrop.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.moseszz007.kokadrop.desktop.platform.KokaIcon
import io.github.moseszz007.kokadrop.desktop.platform.SingleInstance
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
@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
	val options = LaunchOptions.parse(args)

	// Если KokaDrop уже запущен — передаём ему файлы и выходим,
	// чтобы не поднимать второй трей и второй deviceId.
	if (SingleInstance.tryForward(options.sendPaths)) {
		return
	}

	val model = AppViewModel(options)
	model.start()
	SingleInstance.startServer { files -> model.submitExternal(files) }
	Runtime.getRuntime().addShutdownHook(Thread { model.dispose() })

	application {
		var visible by remember { mutableStateOf(!options.hidden || options.sendPaths.isNotEmpty()) }
		val windowState = rememberWindowState(width = 460.dp, height = 700.dp)
		val settings by model.device.settings.collectAsState()

		// Второй запуск ярлыка: показываем окно, а файлы отправляем в текущую сессию.
		val focusRequest by model.focusRequest.collectAsState()
		val externalFiles by model.externalFiles.collectAsState()
		LaunchedEffect(focusRequest, externalFiles) {
			if (focusRequest > 0) {
				visible = true
				if (externalFiles.isNotEmpty()) {
					model.sendFiles(externalFiles)
					model.clearExternal()
				}
			}
		}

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
			title = "KokaDrop",
			decoration = WindowDecoration.Undecorated(),
			transparent = true,
			resizable = true
		) {
			window.minimumSize = Dimension(430, 580)
			window.background = java.awt.Color(0, 0, 0, 0)
			LaunchedEffect(Unit) {
				window.iconImage = KokaIcon.create(64)
			}
			LaunchedEffect(Unit) {
				window.contentPane.attachDropTarget(
					onHover = { model.setDragOver(it) },
					onDrop = { files -> model.sendFiles(files) }
				)
			}
			KokaApp(model = model, window = window, windowState = windowState, onClose = { visible = false })
		}

		if (settings.showPuck) {
			Window(
				onCloseRequest = {},
				state = rememberWindowState(
					position = WindowPosition(Alignment.BottomEnd),
					size = DpSize(96.dp, 96.dp)
				),
				visible = true,
				title = "KokaDrop",
				decoration = WindowDecoration.Undecorated(),
				transparent = true,
				resizable = false,
				alwaysOnTop = true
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
	val sendPaths: List<File>,
	val dataDir: File? = null
) {
	companion object {
		fun parse(args: Array<String>): LaunchOptions {
			var hidden = false
			val paths = ArrayList<File>()
			var collecting = false
			var dataDir: File? = null
			var index = 0
			while (index < args.size) {
				val arg = args[index]
				when {
					arg == "--minimized" || arg == "--hidden" -> hidden = true
					arg == "--send" -> collecting = true
					arg == "--data" -> {
						index++
						if (index < args.size) dataDir = File(args[index])
					}
					collecting && !arg.startsWith("--") -> paths.add(File(arg))
				}
				index++
			}
			return LaunchOptions(hidden, paths.filter { it.exists() }, dataDir)
		}
	}
}
