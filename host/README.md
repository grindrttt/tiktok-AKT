# TikTok AKT для TikTok 47.9.1

Каталог содержит собственный патч AKT и точку входа в процесс TikTok. Для сборки нужен исходный APK TikTok, который хранится отдельно. Версия хоста — 47.9.1, код версии — 2024709010, пакет — `com.zhiliaoapp.musically`. Поддерживается одиночный APK для arm64-v8a и armeabi-v7a с SHA‑256 `aab40c29ee7686d49585be0cce5794c6514b8e9b30ba53e30f8dc48d6588dd48`. [Карточка исходного APK](https://www.apkmirror.com/apk/tiktok-pte-ltd/tik-tok-including-musical-ly/tiktok-47-9-1-release/tiktok-47-9-1-2-android-apk-download/)

## Сборка

Нужны PowerShell, Python 3.11+, JDK 17, Android SDK Platform 36 и Build Tools 36.0.0. Выполните в корне исходников:

```powershell
./host/build-host.ps1 -HostApk 'C:/build/tiktok-47.9.1.apk' `
    -Sdk 'C:/Android/Sdk' -Jdk 'C:/Java/jdk-17' `
    -Python 'C:/Python311/python.exe'
```

Сборка проверяет SHA‑256, компилирует код AKT в отдельный DEX, меняет только нужные записи бинарного манифеста и ресурсы ярлыка, добавляет локальные ресурсы AKT, выполняет выравнивание APK и проверяет подпись. Результат по умолчанию сохраняется в `build/TikTok-AKT-1.0.0-host.apk`. Для установки последовательных тестовых сборок сохраняйте свой ключ в `build/`.

## Запуск тестовой сборки

Используйте тестовое Android-устройство или изолированный эмулятор с Android 8.0+ и без установленного пакета `com.zhiliaoapp.musically`. Тестовая подпись AKT отличается от подписи официального TikTok. Данные и аккаунты на тестовом устройстве не требуются для проверки точки входа.

В штатном экране настроек TikTok должна появиться кнопка **Настройки TikTok AKT**. На главном экране кнопка **AKT** открывает панель быстрых действий, а удержание кнопки открывает настройки. Определение конкретного ролика и управление штатным плеером в этой предварительной сборке пока не подтверждены. Локальный ролик позволяет проверить отдельные жесты, раскладку, правила и пропуски.

## Проверка содержимого

```powershell
python -B ./host/check_host.py --original 'C:/build/tiktok-47.9.1.apk' `
    --patched './build/TikTok-AKT-1.0.0-host.apk' `
    --icon './android/res/drawable-nodpi/akt.png' --demo './android/res/raw/akt_demo.mp4'
```

Тесты реестра, профилей, правил, сегментов и диагностического запроса описаны в [BUILD.md](../BUILD.md). Проверка архива и манифеста описывает содержимое сборки. Запуск и поведение в процессе TikTok проверяются отдельно на Android.

## Благодарности

TTCuz 0.9.0 от tremorttcuz и MargyT от narezany использованы как референсы пользовательского поведения. В исходниках патча AKT использован собственный код AKT. [TTCuz](https://github.com/tremorttcuz/ttcuz-releases/releases/tag/v0.9.0-source) · [MargyT](https://git.narez.xyz/narezany/MargyT)
