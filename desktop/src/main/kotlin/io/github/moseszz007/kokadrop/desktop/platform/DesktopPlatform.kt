package io.github.moseszz007.kokadrop.desktop.platform

import io.github.moseszz007.kokadrop.core.KokaLog
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.Font
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.awt.image.BufferedImage
import java.io.File

/**
 * Приём файлов из Проводника Windows.
 * AWT DropTarget на панели Compose — надёжнее и предсказуемее, чем встроенный DnD Compose,
 * и работает и в основном окне, и в плавающей иконке-приёмнике.
 */
fun Component.attachDropTarget(onHover: (Boolean) -> Unit, onDrop: (List<File>) -> Unit): DropTarget {
	val listener = object : DropTargetAdapter() {
		override fun dragEnter(dtde: DropTargetDragEvent) {
			if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
				onHover(true)
				dtde.acceptDrag(DnDConstants.ACTION_COPY)
			} else {
				dtde.rejectDrag()
			}
		}

		override fun dragOver(dtde: DropTargetDragEvent) {
			if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
				onHover(true)
				dtde.acceptDrag(DnDConstants.ACTION_COPY)
			} else {
				dtde.rejectDrag()
			}
		}

		override fun dragExit(dtde: DropTargetEvent) {
			onHover(false)
		}

		override fun drop(dtde: DropTargetDropEvent) {
			onHover(false)
			try {
				dtde.acceptDrop(DnDConstants.ACTION_COPY)
				val transferable = dtde.transferable
				if (!transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
					dtde.dropComplete(false)
					return
				}
				@Suppress("UNCHECKED_CAST")
				val files = transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<File>
				onDrop(files)
				dtde.dropComplete(true)
			} catch (e: Exception) {
				KokaLog.e("drop", "Не удалось принять файлы", e)
				dtde.dropComplete(false)
			}
		}
	}
	return DropTarget(this, DnDConstants.ACTION_COPY, listener, true)
}

/** Иконка KokaDrop рисуется программно — без внешних ресурсов. */
object KokaIcon {

	fun create(size: Int): BufferedImage {
		val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
		val g = image.createGraphics()
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

		g.paint = GradientPaint(
			0f, 0f, Color(0x3D, 0x7B, 0xFF),
			size.toFloat(), size.toFloat(), Color(0x24, 0xC6, 0xA8)
		)
		g.fillRoundRect(0, 0, size, size, size / 3, size / 3)

		g.color = Color.WHITE
		g.font = Font("Segoe UI", Font.BOLD, (size * 0.62f).toInt())
		val metrics = g.fontMetrics
		val text = "K"
		val x = (size - metrics.stringWidth(text)) / 2
		val y = (size - metrics.height) / 2 + metrics.ascent
		g.drawString(text, x, y)
		g.dispose()
		return image
	}

	fun windowIcon(): List<BufferedImage> = listOf(create(64), create(32), create(16))

	/** Размер окна плавающей иконки-приёмника. */
	val puckSize: Dimension = Dimension(92, 92)
}

/** Определение тёмной темы Windows через реестр. */
object DesktopTheme {

	fun isSystemDark(): Boolean = try {
		val process = ProcessBuilder(
			"reg", "query",
			"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
			"/v", "AppsUseLightTheme"
		).redirectErrorStream(true).start()
		val output = process.inputStream.bufferedReader().readText()
		process.waitFor()
		output.contains("0x0")
	} catch (_: Exception) {
		false
	}
}
