package io.github.moseszz007.kokadrop.core

import kotlinx.coroutines.CompletableDeferred

/** Управление конкретной передачей: пауза и отмена приходят из UI. */
class TransferControl {
	@Volatile
	var paused: Boolean = false

	@Volatile
	var canceled: Boolean = false

	fun togglePause() {
		paused = !paused
	}
}

/**
 * Трекер прогресса: считает скорость со сглаживанием и ETA.
 * Обновление UI идёт не чаще, чем раз в [shouldReport] миллисекунд.
 */
internal class ProgressTracker(
	private val id: String,
	private val peerName: String,
	private val direction: TransferDirection,
	private val totalBytes: Long,
	private val filesTotal: Int,
	private val location: String = ""
) {
	private var bytesDone = 0L
	private var filesDone = 0
	private var state = TransferState.PREPARING
	private var message = ""
	private var lastSampleNanos = System.nanoTime()
	private var lastSampleBytes = 0L
	private var speed = 0.0
	private var lastReport = 0L
	private val startedAt = System.currentTimeMillis()

	fun currentState(): TransferState = state

	fun setState(value: TransferState, note: String = message) {
		state = value
		message = note
	}

	fun addBytes(count: Long) {
		bytesDone += count
		sample()
	}

	fun fileDone() {
		filesDone++
		sample()
	}

	fun snapshot(): TransferProgress {
		sample()
		val speedLong = speed.toLong()
		val remaining = totalBytes - bytesDone
		val eta = if (speedLong > 0 && remaining > 0) remaining / speedLong else -1L
		return TransferProgress(
			id = id,
			peerName = peerName,
			direction = direction,
			state = state,
			bytesDone = bytesDone,
			bytesTotal = totalBytes,
			filesDone = filesDone,
			filesTotal = filesTotal,
			speedBps = speedLong,
			etaSeconds = eta,
			message = message,
			location = location,
			startedAt = startedAt
		)
	}

	fun shouldReport(intervalMs: Long = 80L): Boolean {
		val now = System.currentTimeMillis()
		if (now - lastReport < intervalMs) return false
		lastReport = now
		return true
	}

	private fun sample() {
		val now = System.nanoTime()
		val elapsed = (now - lastSampleNanos) / 1_000_000_000.0
		if (elapsed < 0.15) return
		val instant = (bytesDone - lastSampleBytes) / elapsed
		speed = if (speed <= 0.0) instant else speed * 0.65 + instant * 0.35
		lastSampleNanos = now
		lastSampleBytes = bytesDone
	}
}

/**
 * Входящий запрос на передачу. Пока он не подтверждён, данные не принимаются.
 * Доверенные устройства получают автоприём (настраивается в AppSettings).
 */
class IncomingRequest(
	val id: String,
	val peer: PeerInfo,
	val manifest: Manifest,
	val trusted: Boolean,
	val sas: String,
	val locationLabel: String
) {
	private val decision = CompletableDeferred<Boolean>()

	val isDecided: Boolean get() = decision.isCompleted

	fun accept() {
		if (!decision.isCompleted) decision.complete(true)
	}

	fun reject() {
		if (!decision.isCompleted) decision.complete(false)
	}

	suspend fun awaitDecision(): Boolean = decision.await()
}
