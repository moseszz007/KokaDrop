# Архитектура KokaDrop

## 1. Слои

```
┌──────────────────────────────┐   ┌──────────────────────────────┐
│  desktop (Windows)           │   │  androidApp (Android)        │
│  Compose UI, трей, drop,     │   │  Compose UI, FGS, MediaStore,│
│  автозапуск, SendTo          │   │  BootReceiver, «Поделиться»  │
└──────────────┬───────────────┘   └──────────────┬───────────────┘
               │            KokaDevice (фасад)    │
               └────────────────┬─────────────────┘
                                │
                     ┌──────────▼───────────┐
                     │  core (Kotlin/JVM)   │
                     │  discovery, crypto,  │
                     │  handshake, transfer │
                     └──────────────────────┘
```

`core` — обычный JVM-модуль (байткод Java 8), который одновременно подключается к
desktop-приложению и к Android-приложению. Платформенные модули отвечают только за UI,
системные интеграции и выбор хранилища.

| Файл | Назначение |
|---|---|
| `Discovery.kt` | UDP-мультикаст, таблица устройств, TTL |
| `Crypto.kt` | ECDH/HKDF/AES-GCM/ECDSA, `SessionCipher` |
| `SecureChannel.kt` | кадры, шифрованный канал, рукопожатие |
| `TransferSender.kt` | отправка файлов, пауза/отмена, чтение управления |
| `TransferReceiver.kt` | TCP-сервер, приём чанков, подтверждение |
| `Sources.kt` | раскрытие папок, безопасные пути, приёмник в ФС |
| `Storage.kt` | идентичность, настройки, доверенные устройства |
| `KokaDevice.kt` | фасад: потоки состояния для UI |

## 2. Жизненный цикл соединения

```
Sender                                   Receiver
  │  UDP announce каждый 3 с                 │
  │◄──────────── discovery ─────────────────►│
  │                                          │
  │  TCP connect                             │
  ├─ HELLO (id, name, identity, eph, nonce, sig) ─►
  │◄─ HELLO_ACK (то же + sig по обоим nonce) ──────┤
  ├─ CONFIRM (sig по обоим nonce) ─────────►
  │   [ключ = ECDH(ephA, ephB) → HKDF]        │
  │  MANIFEST (список файлов, объём) ───────►
  │                                          │  проверка места, политика доверия
  │◄──────────────── ACCEPT ─────────────────┤
  ├─ CHUNK × N (тип + индекс файла + offset) ►│  запись в файл
  ├─ FILE_END (индекс) ────────────────────►│  закрытие файла
  ├─ TRANSFER_END ─────────────────────────►│
  │◄──────────────── DONE ───────────────────┤
```

Рукопожатие — три сообщения. Клиент подписывает свои эфемерные ключи и nonce, сервер
подписывает и свои, и клиентские, клиент подтверждает обе стороны. Подменить ключ по
пути нельзя: подпись сервера проверяется долговременным ключом (TOFU-пиннинг), а код SAS
позволяет человеку убедиться глазами при первом знакомстве.

### Кадры

```
[4 байта: длина шифртекста][шифртекст AES-GCM]
  открытый текст: [1 байт: тип][payload]
  nonce: [1 байт направления][3 байта метки][8 байт счётчика]
```

| Тип | Payload |
|---|---|
| `HELLO` / `HELLO_ACK` / `CONFIRM` | JSON (не шифруется, только до установления ключа) |
| `MANIFEST` | JSON: `transferId`, `files[{path,size,modified}]`, `totalBytes` |
| `CHUNK` | `int fileIndex` + `long offset` + данные (до 512 КБ) |
| `FILE_END` | `int fileIndex` |
| `TRANSFER_END` | пусто |
| `CONTROL` | JSON: `accept/reject/pause/resume/cancel/progress/done/error` |

Счётчики nonce независимы для каждого направления, поэтому повтор nonce невозможен,
а порядок кадров проверяется на приёмнике (`offset != ожидаемого` → обрыв с ошибкой).

## 3. Движок передачи

**Отправитель.** Один поток пишет, второй (`KokaDrop-send-reader`) читает управляющие кадры
в ограниченную очередь. Перед каждым чанком проверяются флаги `pause/cancel` и очередь
управления — пауза не блокирует UI и не рвёт соединение.

**Приёмник.** Одно TCP-соединение — одна корутина. Поток данных пишется в `BufferedOutputStream`
непосредственно из буфера расшифровки: лишних копий нет.

**Проверки перед приёмом:**
1. `FileManifest.sanitize` отбрасывает `..`, `/abs`, `C:` и пустые сегменты.
2. `sink.freeBytes() < totalBytes + 1 МБ` → отказ «мало места».
3. Незнакомое устройство → запрос подтверждения (таймаут 60 с).
4. Конфликт имени → `photo.jpg` превращается в `photo (1).jpg`.

**Память.** На соединение: два буфера по 512 КБ (plain/cipher) + буферы расшифровки.
Отправка не аллоцирует чанки: `read` → `sendChunk` → `encryptInto` в переиспользуемый массив.
Гарантированно нет чтения файла в память целиком.

## 4. Windows-клиент

| Интеграция | Реализация |
|---|---|
| Окно | Compose Desktop, 460×760, минимальный размер 430×580 |
| Рамка окна | `WindowDecoration.Undecorated` + прозрачное окно: свои скруглённые углы, заголовок с логотипом и кнопками; перетаскивание за левую часть титлбара, двойной клик — развернуть, встроенный ресайзер по краям |
| Шрифт и иконки | Onest (SIL OFL 1.1) в ресурсах приложения, распаковывается в `%LOCALAPPDATA%\KokaDrop\fonts`; иконки рисуются на Canvas — без растровых ассетов и без зависимости от системных глифов |
| Drag-and-drop | `java.awt.dnd.DropTarget` на панели окна и на плавающей иконке |
| Плавающая иконка (Puck) | второе прозрачное `undecorated`-окно поверх всех, 66 dp, анимация при наведении |
| Трей | `java.awt.SystemTray` + `PopupMenu`: открыть, отправить, выход; двойной клик открывает окно |
| Автозапуск | `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`, запуск `javaw ... --minimized` |
| Проводник | ярлык `%APPDATA%\Microsoft\Windows\SendTo\KokaDrop.lnk`, файлы приходят как `--send <пути>` |
| Тема | чтение `AppsUseLightTheme` из реестра + ручной переключатель |

Почему не drop прямо на иконку трея: `TrayIcon` в AWT не имеет `DropTarget` (иконка живёт
в нативном окне оболочки). Плавающий Puck даёт тот же сценарий — бросок файла на иконку —
и работает поверх любых окон.

## 5. Android-клиент

```
MainActivity ──┐
               ├── KokaAndroid (singleton) ── KokaDevice
KokaService ───┘                                 │
  ├─ foreground (specialUse / dataSync)          ├─ приём в фоне
  ├─ WifiManager.MulticastLock                   ├─ MediaStore Downloads/KokaDrop
  ├─ PARTIAL_WAKE_LOCK на время передачи         └─ уведомления, автоприём
  ├─ ConnectivityManager.NetworkCallback
  └─ BootReceiver → автозапуск
```

- **Фоновый приём.** Сервис держит `KokaDevice` запущенным независимо от Activity:
  входящий запрос приходит в `StateFlow`, сервис показывает уведомление с кнопками.
  Нажатие обрабатывает `NotificationActionReceiver` без открытия интерфейса.
- **Multicast.** Без `MulticastLock` Android отбрасывает UDP-мультикаст — блок
  захватывается на время работы сервиса и отпускается в `onDestroy`.
- **Энергосбережение.** `PARTIAL_WAKE_LOCK` берётся только на активную передачу (таймаут 15 мин).
  В настройках есть переход к отключению оптимизации батареи.
- **Автозапуск.** `BOOT_COMPLETED` и `MY_PACKAGE_REPLACED` → `startForegroundService`.
  На Android 15 `dataSync` из `BOOT_COMPLETED` запрещён, поэтому тип `specialUse`.
- **Хранение.** Android 10+ — `MediaStore.Downloads` с `RELATIVE_PATH=Download/KokaDrop`
  и `IS_PENDING` до конца записи (файл не виден наполовину записанным). Android 8–9 — прямая запись
  в общую папку Загрузки.
- **Отправка.** SAF-пикер (`OpenMultipleDocuments`) и `ACTION_SEND` / `ACTION_SEND_MULTIPLE`
  из других приложений: `UriSource` стримит `content://` без копирования в кэш.

## 6. Состояние и UI

`KokaDevice` публикует четыре `StateFlow` — `peers`, `transfers`, `incoming`, `settings` —
и `SharedFlow<DeviceEvent>` для уведомлений. UI подписывается через `collectAsState()`,
поэтому обе платформы используют одну модель данных и одинаково рисуют прогресс.

`TransferProgress` содержит `bytesDone/bytesTotal/filesDone/filesTotal/speedBps/etaSeconds/state`,
скорость считается с экспоненциальным сглаживанием, обновление UI — не чаще 12 раз в секунду.
