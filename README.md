# Microgrid EMS

Android-застосунок для моніторингу та керування енергією мікрогріду з відновлюваними джерелами: СЕС, ВЕУ, накопичувач (BESS) і зовнішня мережа.

Підсумковий проєкт курсу «Розробка програмного забезпечення мобільних пристроїв» (КПІ ім. Ігоря Сікорського, ТВ-33, варіант 19). Окремі практичні роботи: [android-kotlin-course](https://github.com/xaarlox/android-kotlin-course).

## Можливості
* **Моніторинг**: симуляція мікрогріду в реальному часі (погода → генерація → навантаження → EMS-диспетчер → якість електроенергії), сценарії аварій.
* **Реєстр об'єктів**: CRUD для СЕС, ВЕУ й BESS з валідацією, пошуком, фільтрами й сортуванням.
* **Прогноз**: погода Open-Meteo на 3 дні → очікувана генерація; кеш із TTL, офлайн-режим.
* **Аналітика**: енергобаланс, автономність, власне споживання, CO₂, графіки за період.
* **Тривоги**: детектор за ДСТУ EN 50160, журнал із підтвердженням і фільтрами.

## Архітектура
Clean Architecture + MVVM: `domain` (моделі, бізнес-логіка, інтерфейси репозиторіїв, чистий Kotlin) ← `data` (Room, Retrofit/OkHttp, кеш) ← `ui` (Jetpack Compose, ViewModel + StateFlow). DI зроблено вручну через `AppContainer`.

| Технології | |
|---|---|
| Мова / UI | Kotlin 2.2, Jetpack Compose, Material 3, Navigation Compose |
| Дані | Room (KSP), Retrofit + Gson, OkHttp |
| Асинхронність | Coroutines, Flow / StateFlow |
| Тести | JUnit 4, kotlinx-coroutines-test, Compose UI Test, Room in-memory |
| Збірка | AGP 9.4, R8, build flavors `dev`/`prod`, JaCoCo, GitHub Actions |

## Збірка та запуск
```bash
./gradlew installDevDebug          # dev-версія (можна встановити поруч із prod)
./gradlew testProdDebugUnitTest    # JVM-тести
./gradlew bundleProdRelease        # підписаний AAB (потрібен keystore.properties)
```

Документація:
* [TESTING.md](TESTING.md): піраміда тестів, сценарії, покриття, CI (практичне заняття 25);
* [RELEASE.md](RELEASE.md): підпис, R8, flavors, перевірка, публікація в Google Play (практичне заняття 27);
* [PRIVACY_POLICY.md](PRIVACY_POLICY.md): політика конфіденційності для Play Console;
* `fastlane/metadata/android/`: тексти сторінки в Google Play (uk, en-US).
