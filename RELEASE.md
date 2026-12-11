# Підготовка MicrogridEMS до релізу (практичне заняття 27, просунутий рівень)

## 1. Що змінено в конфігурації збірки (`app/build.gradle.kts`)

| Що | Було | Стало | Навіщо |
|---|---|---|---|
| `targetSdk` | 34 | **36** | Google Play з 31.08.2026 приймає нові застосунки й оновлення лише з target API 36 (Android 16) |
| `versionCode` / `versionName` | 1 / 1.0 | 2 / 1.1.0 | кожне завантаження в Play має мати більший `versionCode` |
| R8 | вимкнено | `optimization { enable = true }` | DSL AGP 9.3+: стиснення та обфускація коду + оптимізоване стиснення ресурсів |
| Keep-правила | порожній файл | `src/main/keepRules/rules.keep` | Gson-DTO Open-Meteo створюються через рефлексію і без правил зламалися б після R8 |
| Підпис | — | `signingConfigs.release` з `keystore.properties` або змінних середовища | секрети не потрапляють у Git |
| Build flavors | — | `dev` і `prod` | dev ставиться поруч із prod (`.dev`), має іншу назву і логує тіла HTTP-запитів |
| Логування мережі | BASIC у debug | release: NONE, dev: BODY, prod debug: BASIC | у релізі в logcat нічого не витікає |

### Варіанти збірки
| Варіант | applicationId | Призначення |
|---|---|---|
| `devDebug` | `com.xaarlox.microgrid_ems.dev` | розробка, детальні логи, можна встановити поруч із prod |
| `prodDebug` | `com.xaarlox.microgrid_ems` | тести, покриття коду (CI) |
| `prodRelease` | `com.xaarlox.microgrid_ems` | **Google Play**: R8 + підпис |
| `devRelease` | `com.xaarlox.microgrid_ems.dev` | перевірка R8 на тестовому оточенні |

## 2. Ключ підпису

```bash
keytool -genkeypair -v \
  -keystore microgrid-release.jks \
  -alias microgrid \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Valeriia Fedorenko, OU=TV-33, O=KPI, L=Kyiv, C=UA"
```

Скопіюйте `keystore.properties.example` → `keystore.properties` і заповніть шлях і паролі. Обидва файли (`*.jks`, `keystore.properties`) додано в `.gitignore`.

> **Google Play App Signing.** Цим ключем підписується лише *upload*-бандл. Ключ, яким підписано застосунок на пристроях користувачів, зберігає Google. Якщо upload-ключ загубиться, його можна скинути через підтримку Play Console. Але резервну копію `.jks` і паролів однаково треба зберігати в менеджері паролів.

## 3. Збірка

```bash
./gradlew bundleProdRelease     # AAB для Google Play → app/build/outputs/bundle/prodRelease/app-prod-release.aab
./gradlew assembleProdRelease   # APK для прямого встановлення → app/build/outputs/apk/prod/release/app-prod-release.apk
```

R8 також створює `app/build/outputs/mapping/prodRelease/mapping.txt`. Його потрібно завантажити в Play Console (App bundle explorer → Downloads → ReTrace mapping file), щоб стек-трейси крашів були читабельними.

### Перевірка підпису та встановлення
```bash
apksigner verify --print-certs app/build/outputs/apk/prod/release/app-prod-release.apk
adb install -r app/build/outputs/apk/prod/release/app-prod-release.apk

# AAB → набір APK під конкретний пристрій (так само робить Google Play)
bundletool build-apks --bundle=app/build/outputs/bundle/prodRelease/app-prod-release.aab \
  --output=microgrid.apks --ks=microgrid-release.jks --ks-key-alias=microgrid --connected-device
bundletool install-apks --apks=microgrid.apks
```

### Ефект R8 (заповнити після збірки)
| Збірка | Розмір APK | Кількість класів (APK Analyzer) |
|---|---|---|
| prodDebug | … МБ | … |
| prodRelease (R8) | … МБ | … |

Як виміряти: Android Studio → *Build → Analyze APK…* або `ls -lh app/build/outputs/apk/prod/*/`.

## 4. Перевірка після оптимізації

R8 видаляє й перейменовує код, тому release-збірку перевіряють окремо від debug. Мінімальний сценарій:

| # | Функція | Що може зламати R8 | Очікуваний результат |
|---|---|---|---|
| 1 | Запуск, реєстр заповнюється демо-об'єктами | Room-сутності | 4 демо-об'єкти у вкладці «Об'єкти» |
| 2 | Моніторинг оновлюється щосекунди | корутини, Flow | значення на дашборді змінюються |
| 3 | Вкладка «Прогноз» з мережею | **Gson-DTO (рефлексія)** | прогноз на 3 дні, не «порожня відповідь» |
| 4 | Прогноз без мережі (режим польоту) | обробка помилок | кешовані дані з позначкою |
| 5 | Додавання / редагування / видалення об'єкта | Room, навігація з аргументом | зміни зберігаються після перезапуску |
| 6 | Сценарії аварії на дашборді | enum-и в Room | острівний режим, тривоги в журналі |
| 7 | Аналітика за 24 год / тиждень | агрегація | графіки побудовані |
| 8 | Налаштування: зберегти, «За замовчуванням» | валідатори | значення застосовуються |
| 9 | Поворот екрана, темна тема | ViewModel, тема | стан не втрачається |

### Матриця сумісності
| Пристрій | Android (API) | Форм-фактор | Результат |
|---|---|---|---|
| Емулятор Pixel 2 | 7.0 (24) — minSdk | телефон | ☐ |
| Емулятор Pixel 4 | 10 (29) | телефон | ☐ |
| Фізичний телефон | 14–15 (34–35) | телефон | ☐ |
| Емулятор Pixel Tablet | 16 (36) — targetSdk | планшет | ☐ |

Особливості Android 16 при target 36: обов'язковий edge-to-edge (у застосунку вже є `enableEdgeToEdge()`), передбачувана анімація «Назад» (навігація через Navigation Compose її підтримує), обмеження орієнтації ігноруються на великих екранах (макет адаптивний).

## 5. Публікація в Google Play
1. **Play Console → Create app**: назва «Microgrid EMS», мова за замовчуванням українська, тип *App*, безкоштовний.
2. **App integrity**: увімкнути *Play App Signing*, завантажити AAB, підписаний upload-ключем.
3. **Store listing**: тексти в `fastlane/metadata/android/uk` і `en-US`. Іконка 512×512, feature graphic 1024×500, мінімум 2 скріншоти телефона і, за бажання, планшета.
4. **App content**:
   * *Privacy policy*: опублікувати `PRIVACY_POLICY.md` (наприклад, через GitHub Pages) і вказати URL;
   * *Data safety*: дані не збираються і не передаються третім сторонам; є мережевий запит до Open-Meteo з координатами з налаштувань (не прив'язаними до користувача, без акаунта);
   * *Content rating*: анкета IARC, категорія «Утиліти/продуктивність», очікуваний рейтинг 3+;
   * *Target audience*: 18+ (оператори енергооб'єктів), без реклами.
5. **Testing → Internal testing**: створити реліз з AAB, додати тестувальників за email і зібрати відгуки. Для нового особистого акаунта розробника потрібне закрите тестування з 12 тестувальниками протягом 14 днів, лише тоді можна подавати на продакшн.
6. **Production**: поетапне розгортання (staged rollout) 20 % → 50 % → 100 % зі стеженням за *Android vitals* (краші, ANR).

## 6. Автоматизація
* `.github/workflows/tests.yml` — тести на кожен push / PR (див. `TESTING.md`);
* `.github/workflows/release.yml` — на тег `v*`: unit-тести → `bundleProdRelease` + `assembleProdRelease` з ключем із GitHub Secrets → перевірка підпису `apksigner` → артефакти (AAB, APK, mapping.txt).

```bash
git tag v1.1.0 && git push origin v1.1.0   # запускає release.yml
```

## 7. Версіонування
`versionName` — семантичне (MAJOR.MINOR.PATCH), `versionCode` — ціле число, що зростає з кожним завантаженням у Play. Опис змін для користувачів — у `fastlane/metadata/android/<мова>/changelogs/<versionCode>.txt`.
