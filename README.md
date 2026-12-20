# Hebrew Learning

Офлайн-словарь и учебное приложение для Android. В разделе «Обучение» показаны категории и количество слов, в «Проверке» можно отвечать голосом, а в «Словаре» показаны написание, произношение и русский перевод.

## Листы с карточками

Для генерации иллюстраций и сборки листов используй [шаблон карточек](design/illustrations/card-sheet-template/README.md). Там закреплены визуальные эталоны, контрольный лист и команда сборки.

## Локальная сборка

Нужны JDK 17 или новее и Android SDK Platform 35 с Android SDK Build-Tools 35.0.0. Укажи расположение SDK через `ANDROID_HOME` или `sdk.dir` в `local.properties`.

Для подготовки встроенного Zipformer2 на Linux дополнительно нужны Python 3.12+, NDK 28.2.13676358 и CMake 3.22.1. Укажи SDK в `ANDROID_HOME` и выполни:

```sh
python3 diagnostics/embedded-speech/tools/prepare.py zipformer --work build/heb-speech
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Подготовка проверяет SHA-256 модели и зависимостей по `diagnostics/embedded-speech/tools/dependencies.json`. Для уже подготовленного набора укажи `-PhebModelBundle=/path/to/zipformer`. Само приложение работает офлайн на ARM64 с Android 8.0 (API 26) или новее.

Диагностику можно собрать отдельно с тем же набором:

```sh
./gradlew -p diagnostics/embedded-speech -PhebModelBundle="$PWD/build/heb-speech/zipformer" assembleDebug testDebugUnitTest lintDebug
```

Сборка упаковывает `data/hebrew-core-300.json` и `design/card-style.json` в Android assets. Kotlin-загрузчик читает их как UTF-8 и использует исходные идентификаторы записей. Дополнительные поля можно добавлять к существующей структуре.
