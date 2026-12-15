# Hebrew Learning

Офлайн-словарь и учебное приложение для Android. В разделе «Обучение» показаны категории и количество слов, а в «Словаре» — написание, произношение и русский перевод.

## Локальная сборка

Нужны JDK 17 или новее и Android SDK Platform 35 с Android SDK Build-Tools 35.0.0. Укажи расположение SDK через `ANDROID_HOME` или `sdk.dir` в `local.properties`.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Первая сборка загружает Gradle и зависимости. Само приложение работает офлайн и поддерживает Android 8.0 (API 26) и новее.

Сборка упаковывает `data/hebrew-core-300.json` и `design/card-style.json` в Android assets. Kotlin-загрузчик читает их как UTF-8 и использует исходные идентификаторы записей. Дополнительные поля можно добавлять к существующей структуре.
