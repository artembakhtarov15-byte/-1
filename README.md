# Goblin VPN

**Версия:** `0.3.10`

## Отчеты об ошибках

Отправка отчета включается только после согласия пользователя. В настройках можно
указать HTTPS endpoint сервера-приемника.

Перед отправкой отчет очищается от URL-протоколов профилей, UUID, паролей,
IP-адресов и email. Сервер в каталоге `server/` сохраняет отчеты в SQLite.

Android-клиент для импорта профилей VLESS/Xray.

## Возможности MVP

- ввод `vless://` ссылки вручную;
- импорт профиля по QR-коду;
- сохранение профилей на устройстве;
- выбор профиля для подключения;
- запрос разрешения Android VPN;
- экран настроек на Jetpack Compose с сохранением параметров, настройками туннеля и прокси для выбранных приложений;
- запуск Xray-core и создание Android TUN-интерфейса;
- поддержка распространённых параметров VLESS для TCP, WebSocket, gRPC и XHTTP.
- фоновое изображение и значок Goblin VPN.

## Структура ядра

- `XrayEngine` инициализирует libv2ray и запускает Xray из конфигурации.
- `XrayConfigBuilder` преобразует VLESS URI в JSON-конфигурацию Xray.
- `GoblinVpnService` создаёт Android TUN и передаёт его в ядро.
- `libv2ray.aar` расположен в `app/libs/`.

## Поддерживаемые профили

Клиент импортирует и запускает профили:

- VLESS: TCP, WebSocket, gRPC, XHTTP, TLS и Reality;
- Trojan;
- VMess;
- Shadowsocks;
- Hysteria2.

Профили можно вводить вручную, импортировать через QR-код или добавлять из HTTPS-подписки.

## Сборка

Требования:

- Android Studio с JDK 17;
- Android SDK 36 и NDK 27.0.12077973;
- для Android-пакета с подписью: keystore и секреты CI.

Локальная сборка:

```bash
./gradlew testDebugUnitTest assembleDebug
```

Release-сборка использует R8 и подпись по переменным среды:

```bash
ANDROID_RELEASE_KEYSTORE=/absolute/path/release.jks \
ANDROID_RELEASE_STORE_PASSWORD=... \
ANDROID_RELEASE_KEY_ALIAS=... \
ANDROID_RELEASE_KEY_PASSWORD=... \
./gradlew assembleRelease
```

GitHub Actions запускает тесты и собирает release при пуше в `main`, pull request и теге `v*`. Теги автоматически создают GitHub Release с APK и SHA-256-суммой.

## Безопасность релиза

- release-сборка минифицируется R8;
- приложение помечено как недебажное в манифесте;
- резервное копирование приложения отключено;
- HTTPS-подписки и импортируемые URI проходят локальную валидацию;
- SOCKS5 логин и пароль хранятся в EncryptedSharedPreferences на Android Keystore;
- при наличии секрета `ANDROID_RELEASE_CERT_SHA256` release-сборка проверяет SHA-256 отпечаток APK-подписи.
