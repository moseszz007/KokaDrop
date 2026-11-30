package io.github.moseszz007.kokadrop.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Сквозная проверка сети без реальной сети: сервер и клиент в одном процессе,
 * обмен через 127.0.0.1. Проверяются рукопожатие, шифрование, чанки и структура папок.
 */
class TransferSmokeTest {

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val tempDirs = ArrayList<File>()

	@AfterTest
	fun tearDown() {
		scope.cancel()
		tempDirs.forEach { it.deleteRecursively() }
	}

	@Test
	fun filesAndFoldersArriveIntact() = runBlocking {
		val payload = tempDir("payload")
		val incoming = tempDir("incoming")

		val root = File(payload, "Отпуск").apply { mkdirs() }
		val big = File(root, "video.bin")
		val bigBytes = ByteArray(3 * 1024 * 1024 + 123)
		java.util.Random(42).nextBytes(bigBytes)
		big.writeBytes(bigBytes)

		val nested = File(root, "фото").apply { mkdirs() }
		File(nested, "кадр 1.txt").writeText("привет KokaDrop")

		val empty = File(root, "пустой.txt")
		empty.writeBytes(ByteArray(0))

		val serverIdentity = LocalIdentity(
			UUID.randomUUID().toString(), "Телефон", KokaConfig.PLATFORM_ANDROID, KokaCrypto.newKeyPair()
		)
		val clientIdentity = LocalIdentity(
			UUID.randomUUID().toString(), "Ноутбук", KokaConfig.PLATFORM_WINDOWS, KokaCrypto.newKeyPair()
		)

		val finalState = AtomicReference<TransferProgress?>()
		val server = TransferServer(
			me = serverIdentity,
			sinkFactory = { FileIncomingSink(incoming) },
			isTrusted = { true },
			onIncoming = { it.accept() },
			onProgress = { progress -> finalState.set(progress) },
			onTrust = { }
		)
		val port = server.start(scope)
		assertTrue(port > 0, "Сервер не занял порт")

		val sources = Sources.fromPaths(listOf(root))
		assertEquals(3, sources.size, "Ожидались 3 файла")

		val result = TransferSender(clientIdentity).send(
			transferId = UUID.randomUUID().toString(),
			host = "127.0.0.1",
			port = port,
			peerName = "Телефон",
			sources = sources,
			control = TransferControl(),
			onProgress = { }
		)

		assertTrue(result is TransferResult.Success, "Передача не удалась: $result")

		val receivedRoot = File(incoming, "Отпуск")
		val receivedBig = File(receivedRoot, "video.bin")
		assertTrue(receivedBig.exists(), "Крупный файл не принят")
		assertEquals(bigBytes.size.toLong(), receivedBig.length(), "Размер крупного файла не совпал")
		assertTrue(bigBytes.contentEquals(receivedBig.readBytes()), "Содержимое крупного файла повреждено")

		val receivedNested = File(File(receivedRoot, "фото"), "кадр 1.txt")
		assertTrue(receivedNested.exists(), "Вложенный файл не принят")
		assertEquals("привет KokaDrop", receivedNested.readText(), "Текст внутри вложенного файла изменён")

		val receivedEmpty = File(receivedRoot, "пустой.txt")
		assertTrue(receivedEmpty.exists(), "Пустой файл не создан")
		assertEquals(0L, receivedEmpty.length())

		Thread.sleep(150)
		assertEquals(TransferState.DONE, finalState.get()?.state, "Получатель не перешёл в состояние DONE")

		server.stop()
	}

	@Test
	fun wrongPortProducesFailureNotCrash() = runBlocking {
		val identity = LocalIdentity(
			UUID.randomUUID().toString(), "Тест", KokaConfig.PLATFORM_WINDOWS, KokaCrypto.newKeyPair()
		)
		val source = File(tempDir("single"), "a.txt")
		source.writeText("данные")
		val sources = Sources.fromPaths(listOf(source))

		val result = TransferSender(identity).send(
			transferId = UUID.randomUUID().toString(),
			host = "127.0.0.1",
			port = 1,
			peerName = "Никто",
			sources = sources,
			control = TransferControl(),
			onProgress = { }
		)
		assertTrue(result is TransferResult.Failure, "Ожидалась ошибка подключения, получено: $result")
	}

	@Test
	fun pathTraversalIsRejected() {
		assertEquals(null, FileManifest.sanitize("../../windows/system32/evil.dll"))
		assertEquals(null, FileManifest.sanitize("C:\\Windows\\evil.dll"))
		assertEquals(null, FileManifest.sanitize("/etc/passwd"))
		assertEquals("папка/файл.txt", FileManifest.sanitize("папка/файл.txt"))
		assertEquals("a/b.txt", FileManifest.sanitize("a\\b.txt"))
	}

	private fun tempDir(name: String): File {
		val dir = File(System.getProperty("java.io.tmpdir"), "kokadrop-$name-${UUID.randomUUID()}")
		dir.mkdirs()
		tempDirs.add(dir)
		return dir
	}
}
