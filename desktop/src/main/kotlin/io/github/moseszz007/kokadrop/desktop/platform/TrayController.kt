package io.github.moseszz007.kokadrop.desktop.platform

import io.github.moseszz007.kokadrop.core.KokaLog
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import javax.swing.SwingUtilities

/**
 * Иконка KokaDrop в системном трее.
 * Меню: открыть окно, отправить файлы, выход. Двойной клик — открыть окно.
 */
object TrayController {
	private var trayIcon: TrayIcon? = null

	fun install(onOpen: () -> Unit, onSend: () -> Unit, onQuit: () -> Unit, status: () -> String) {
		if (trayIcon != null) return
		if (!SystemTray.isSupported()) {
			KokaLog.e("tray", "Системный трей недоступен")
			return
		}
		try {
			val menu = PopupMenu()

			val openItem = MenuItem("Открыть KokaDrop")
			openItem.addActionListener { onOpen() }
			menu.add(openItem)

			val sendItem = MenuItem("Отправить файлы…")
			sendItem.addActionListener { onSend() }
			menu.add(sendItem)

			menu.addSeparator()

			val quitItem = MenuItem("Выход")
			quitItem.addActionListener { onQuit() }
			menu.add(quitItem)

			val icon = TrayIcon(KokaIcon.create(32), status(), menu)
			icon.isImageAutoSize = true
			icon.addActionListener { onOpen() }

			SystemTray.getSystemTray().add(icon)
			trayIcon = icon
		} catch (e: Exception) {
			KokaLog.e("tray", "Не удалось установить иконку в трей", e)
		}
	}

	fun updateTooltip(text: String) {
		val icon = trayIcon ?: return
		SwingUtilities.invokeLater {
			try {
				icon.toolTip = text
			} catch (_: Exception) {
			}
		}
	}

	fun uninstall() {
		val icon = trayIcon ?: return
		trayIcon = null
		try {
			SystemTray.getSystemTray().remove(icon)
		} catch (_: Exception) {
		}
	}
}
