package io.github.moseszz007.kokadrop.desktop.platform

import io.github.moseszz007.kokadrop.core.KokaLog
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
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
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

		// Акцентная плашка.
		g.color = Color(0x4F, 0x7C, 0xFF)
		g.fillRoundRect(0, 0, size, size, size / 3, size / 3)

		// Тот же знак, что и в логотипе: две встречные стрелки.
		val s = size.toFloat()
		g.color = Color.WHITE
		g.stroke = BasicStroke(s * 0.10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)

		g.drawLine((0.18f * s).toInt(), (0.33f * s).toInt(), (0.74f * s).toInt(), (0.33f * s).toInt())
		g.drawLine((0.60f * s).toInt(), (0.19f * s).toInt(), (0.78f * s).toInt(), (0.33f * s).toInt())
		g.drawLine((0.60f * s).toInt(), (0.47f * s).toInt(), (0.78f * s).toInt(), (0.33f * s).toInt())

		g.drawLine((0.82f * s).toInt(), (0.67f * s).toInt(), (0.26f * s).toInt(), (0.67f * s).toInt())
		g.drawLine((0.40f * s).toInt(), (0.53f * s).toInt(), (0.22f * s).toInt(), (0.67f * s).toInt())
		g.drawLine((0.40f * s).toInt(), (0.81f * s).toInt(), (0.22f * s).toInt(), (0.67f * s).toInt())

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
