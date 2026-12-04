# KiloDrop

Android-віджет для відстеження ваги: графік прогресу на головному екрані, щоденні записи з тегами (зокрема
власними) й нотатками, «Щоденник» із календарем і пошуком, «Причини» (що зазвичай буває після кожного тегу),
нагадування зважитись, приватний режим віджета, ІМТ, копія у файл і в Google Drive.

Kotlin, Jetpack Compose, Glance (віджет), Room 3.

## Збірка

Потрібні JDK 17+ та Android SDK (шлях у `local.properties`: `sdk.dir=...`).

```bash
./gradlew :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk (підписаний)
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug         # встановити на підключений телефон
./gradlew :app:testDebugUnitTest    # тести
./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true   # + скріншоти в app/build/screenshots
```

Release підписується ключем, шлях і пароль якого лежать у `keystore.properties` (не в git).
Сам ключ: `~/.android/kilodrop-release.jks`. Зробіть копію обох файлів: без них застосунок
не можна буде оновити поверх встановленого.

Синхронізація з Google Drive потребує одноразового налаштування: [docs/google-drive.md](docs/google-drive.md).
Копія у файл працює без нього.

## Структура

| Тека (`app/src/main/kotlin/app/kilodrop`) | Що там |
|---|---|
| `domain` | прогрес, прогноз, ІМТ, дати й формати |
| `data` | Room та репозиторій |
| `chart` | графік на `android.graphics`, спільний для застосунку й віджета |
| `ui` | екрани Compose |
| `widget` | віджет Glance (малий, середній, великий) |
| `reminder` | щоденне нагадування зважитись (WorkManager) |
| `sync` | формат копії, злиття, Google Drive |

## Ще не зроблено

Одиниці lb, картка про застій ваги.

## Ліцензія

© 2026 appstead. [GNU AGPL-3.0-or-later](LICENSE) з додатковими умовами з [NOTICE](NOTICE).

- Можна користуватися, вивчати, змінювати й поширювати, зокрема комерційно.
- Кожен, хто поширює застосунок чи похідну від нього роботу (або дає користуватися зміненою версією
  через мережу), мусить відкрити весь вихідний код під цією ж ліцензією. Закрити код не можна.
- Назва «KiloDrop» і логотип не передаються: поширюваний форк мусить мати іншу назву та іконку.
- Окремий дозвіл дозволяє лінкування з бібліотеками Google Play services.

Поширюючи APK, дайте доступ до коду саме цієї версії (наприклад, тег `v<версія>` у репозиторії).
Як долучитися: [CONTRIBUTING.md](CONTRIBUTING.md). Ліцензії сторонніх компонентів перелічені в NOTICE,
тексти в `licenses/`.
