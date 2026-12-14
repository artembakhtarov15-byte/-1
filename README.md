# Goblin VPN

**Версия:** `0.2.1`

Android-клиент для импорта профилей VLESS/Xray.

## Возможности MVP

- ввод `vless://` ссылки вручную;
- импорт профиля по QR-коду;
- сохранение профилей на устройстве;
- выбор профиля для подключения;
- запрос разрешения Android VPN;
- запуск Xray-core и создание Android TUN-интерфейса;
- поддержка распространённых параметров VLESS для TCP, WebSocket, gRPC и XHTTP.
- фоновое изображение и значок Goblin VPN.

## Структура ядра

- `XrayEngine` инициализирует libv2ray и запускает Xray из конфигурации.
- `XrayConfigBuilder` преобразует VLESS URI в JSON-конфигурацию Xray.
- `GoblinVpnService` создаёт Android TUN и передаёт его в ядро.
- `libv2ray.aar` расположен в `app/libs/`.

## Сборка

1. Установите Android Studio с Android SDK 35.
2. Откройте проект в Android Studio.
3. Запустите конфигурацию `app`.
