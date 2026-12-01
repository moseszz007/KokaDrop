# KokaDrop

Быстрая передача файлов и папок между **Windows** и **Android** по локальной сети.
Без облака, без аккаунтов, без настройки — устройства находят друг друга сами.

```
Windows  ─────  Wi-Fi / Ethernet  ─────  Android
        UDP discovery + TCP (AES-256-GCM)
```

## Возможности

| | |
|---|---|
| **Поиск устройств** | UDP-мультикаст `239.255.42.99:47821` + широковещательный пакет. Устройства появляются в списке за 1–3 секунды. |
| **Шифрование** | ECDH (P-256) + HKDF-SHA256 → AES-256-GCM. Подписи ECDSA привязывают сессию к идентичностям, поэтому MITM ломает рукопожатие. |
| **Доверенные устройства** | Первое подключение — подтверждение и 6-значный код сверки. Дальше автоприём без вопросов. |
| **Передача** | Отдельные файлы, несколько файлов и папки с сохранением структуры. Потоковые чанки по 512 КБ. |
| **Прогресс** | Скорость, ETA, объём, пауза и отмена. Конфликты имён решаются автоматически (`photo (1).jpg`). |
| **Windows** | Минималистичный интерфейс со своей рамкой окна, шрифт Onest, светлая/тёмная тема, трей, автозапуск, полупрозрачная плавающая иконка-приёмник для drag-and-drop, пункт «Отправить → KokaDrop» в Проводнике. |
| **Android** | Постоянный foreground-сервис, приём в фоне, уведомления с кнопками «Принять/Отклонить», автозапуск после перезагрузки, отправка через «Поделиться». |

## Структура

```
KokaDrop/
├─ core/        ядро: discovery, рукопожатие, крипто, движок передачи (общее для обеих платформ)
├─ desktop/     Windows-клиент: Compose Desktop, трей, drag-and-drop, автозапуск
├─ androidApp/  Android-клиент: Compose, foreground-сервис, MediaStore, «Поделиться»
└─ docs/        архитектура и план сборки/проверки
```

## Быстрый старт

Готовый APK: [KokaDrop-0.1.0-debug.apk](https://github.com/moseszz007/KokaDrop/releases/download/v0.1.0/KokaDrop-0.1.0-debug.apk)

### Windows

```powershell
# нужен JDK 17+ и путь без кириллицы (Gradle-тест-воркер её не переносит)
cd KokaDrop
.\gradlew.bat :desktop:run
```

Упаковка в установщик:

```powershell
.\gradlew.bat :desktop:packageMsi   # build/compose/binaries/main/msi
.\gradlew.bat :desktop:packageExe   # build/compose/binaries/main/exe
```

### Android

1. Поставить Android SDK (platform 35, build-tools 35.0.0) или открыть проект в Android Studio.
2. Собрать debug-APK:

```powershell
.\gradlew.bat :androidApp:assembleDebug
# готовый файл: androidApp\build\outputs\apk\debug\androidApp-debug.apk
```

APK подписан debug-ключом и ставится на телефон:

```powershell
adb install -r androidApp\build\outputs\apk\debug\androidApp-debug.apk
```

> Проект можно держать и в пути с кириллицей: в `gradle.properties` включён
> `android.overridePathCheck=true`, иначе AGP отказывается собирать.

## Как это работает

```
Discovery  →  Handshake/Auth  →  Transfer Engine  →  UI / OS
  UDP            TCP + ECDH         чанки 512 КБ       Compose, трей,
  multicast      AES-256-GCM        AES-GCM, прогресс  сервис, MediaStore
```

Подробности: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
Сборка, тесты и чек-лист проверки: [docs/BUILD_AND_TEST.md](docs/BUILD_AND_TEST.md).

## Безопасность

- Ключи создаются на устройстве и не покидают его: пара EC P-256 хранится в приватной папке приложения.
- Каждая передача — новая эфемерная пара ключей, поэтому компрометация одной сессии не раскрывает прошлые.
- Первое соединение подтверждает пользователь, код сверки (SAS) одинаков на обеих сторонах.
- Пути при приёме нормализуются: `..`, абсолютные пути и диски Windows отбрасываются.
- Размер кадра ограничен, очередь управления ограничена — поток не может «раздуть» память.

## Ограничения

- Только Windows 10/11 и Android 8.0+ (API 26). macOS, iOS, Linux и веб не поддерживаются.
- Работает в пределах одной локальной сети; через интернет — только VPN (например, ZeroTier/WireGuard).
- Системная иконка в трее Windows (AWT `TrayIcon`) не принимает файлы — для этого сделана
  плавающая иконка-приёмник (Puck), которую можно бросить поверх любого окна.
- Приём на Android идёт в `Загрузки/KokaDrop` через MediaStore; для Android 8–9 нужен доступ к памяти.
- Android 15 ограничивает запуск `dataSync`-сервисов из `BOOT_COMPLETED`, поэтому используется тип `specialUse`.
