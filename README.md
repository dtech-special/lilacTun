# lilacTun

Non-root VPN-клиент на ядре sing-box (libbox), Kotlin + Jetpack Compose + Material 3 Expressive.
Репозиторий: https://github.com/dtech-special/lilacTun

## Перед сборкой
1. Положите gomobile-сборку ядра в `app/libs/libbox.aar` (sing-box 1.10.x, пакет `io.nekohasekai.libbox`).
2. Положите вариативный шрифт Google Sans Flex в `app/src/main/res/font/google_sans_flex.ttf`
   (без него используется системный шрифт).
3. Откройте папку в Android Studio (Narwhal+), дождитесь Gradle Sync.

## Лицензия
GNU GPL v3 (см. `LICENSE`). Ядро sing-box тоже распространяется под GPLv3+, лицензии совместимы.
