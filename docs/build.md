# Сборка

Нужны JDK 17 и Android SDK с платформой 37.2. Путь к SDK укажи в `local.properties`:

    sdk.dir=/path/to/android-sdk

Проверить и собрать:

    ./gradlew testDebugUnitTest assembleRelease

APK появится в `app/build/outputs/apk/release`

## Подпись

Без ключа сборка получится неподписанной, и Android её не установит. Создай `keystore.properties` вне репозитория с полями `storeFile`, `storePassword` и `keyAlias`. Пароль ключа должен совпадать с `storePassword`. Путь к файлу добавь в `local.properties`:

    signing.properties=/path/to/keystore.properties

Обновление ставится поверх старой версии, только если обе подписаны одним ключом

## Релиз

1. Увеличь `versionCode` в `app/build.gradle.kts` и `version` в `build.gradle.kts`, запиши изменения в `CHANGELOG.md`
2. Собери подписанный APK
3. Создай релиз на GitHub с тегом вида `v1.1` и приложи один файл `.apk`

Приложение находит новую версию по тегу последнего релиза. Черновики и предварительные релизы оно не видит

## Движок разметки

Готовые библиотеки лежат в `model/src/main/jniLibs`. Пересобирать их нужно после правок в `native`. Скрипт работает на Linux x86_64, для него нужны Rust с целями `aarch64-linux-android` и `x86_64-linux-android`, а также Android NDK:

    ANDROID_NDK_HOME=/path/to/ndk native/build.sh

Тесты движка:

    cd native && cargo test --release -p ftmljni

## Рейтинг английской вики

    python3 tools/update_ratings.py

Скрипт скачает около 60 МБ и обновит `en-ratings.json`

## Тест на настоящем каталоге

`RealCatalogTest` пропускается, если не заданы переменные `CATALOG_TSV` и `RATINGS_TSV`. Порядок колонок виден в функции `load` этого теста
