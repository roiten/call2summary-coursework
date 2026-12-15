# Call2Summary (GigaSttApp)

Android-приложение: локальная расшифровка телефонных разговоров и локальное резюме.
**Всё считается на устройстве, без облачных API.**

- Распознавание речи: [gigastt](https://github.com/ekhodzitsky/gigastt) (GigaAM v3 RNN-T INT8, ONNX Runtime, CPU) через `gigastt-uniffi`.
- Резюме: **Gemma 2 2B IT (GGUF Q4_K_M)** через [llama.cpp](https://github.com/ggml-org/llama.cpp) — C++-движок на CPU, JNI-мост в `app/src/main/cpp`.
- Хранение: Room (записи, расшифровки, спикеры, реплики, резюме) + DataStore (настройки).

---

## 1. Статус проекта

| Возможность | Состояние |
|---|---|
| Импорт папки с записями (SAF), список записей | ✅ работает |
| Распознавание речи + диаризация на устройстве | ✅ работает |
| Сохранение расшифровки и резюме в Room, восстановление после перезапуска | ✅ работает |
| Настройки в DataStore, постоянный доступ к папке | ✅ работает |
| **Генерация резюме локальной LLM (CPU)** | ✅ **работает на устройстве** |
| Генерация резюме на GPU | ❌ снято с задачи по решению продукта (см. §5) |

Сборка: `:app:assembleDebug` ✅ · юнит-тесты: **41 зелёный** ✅ · инструментальные тесты LLM проходят на устройстве (§8).

> [!IMPORTANT]
> **Длинные транскрипты (15–20 тыс. токенов) одним запросом невозможны** на устройстве с ~2 ГБ
> доступной памяти: только KV-cache занял бы ~2 ГБ при бюджете в 2 ГБ.
> Разбиение транскрипта на части обязательно. Расчёт, схема rolling summary
> и разбор идеи «prefill на GPU / decode на CPU» — в **[README-long-context.md](README-long-context.md)**.

Замеры на Huawei HED-LX9 (Kirin 9010S), 6 потоков CPU:

| Метрика | Значение |
|---|---|
| Загрузка GGUF (1.6 ГБ, mmap) | ~5.7 с |
| TTFT (промпт ~300 символов) | ~5.5 с |
| Генерация 64 токенов | ~8.5 с (≈7.5 ток/с) |
| Полное резюме | ~13–14 с |

---

## 2. Задача (from product)

1. Пользователь выбирает папку с записями → запись распознаётся → на экране записи кнопка **«Получить резюме»**.
2. Резюме строит локальная LLM. Облако запрещено.
3. Резюме должно строиться **на самом смартфоне** (CPU), без серверов и без GPU-рантаймов.

> История: изначально требовался GPU (MLC LLM + Vulkan/OpenCL). После того как MLC на Huawei
> упёрся в ограничения платформы (см. §5), продукт выбрал CPU-бэкенд на llama.cpp: он собирается
> одной командой и работает на любом arm64-устройстве.

---

## 3. Архитектура

Слои разделены по диаграммам из `structure/` (ER + sequence).

```
MainActivity / Compose  →  AppViewModel  →  domain (use cases)  →  data  →  Room / DataStore / SAF
                                                                        ↘  LlamaBridge (llama.cpp, JNI) / gigastt (native)
```

| Слой | Пакет | Содержимое |
|---|---|---|
| Presentation | `app.gigastt.demo` | `MainActivity`, Compose-экраны, `AppViewModel` (только состояние + вызовы use case-ов) |
| Domain | `domain/model`, `domain/repository`, `domain/usecase` | `Recording`, `Transcription`, `Summary`, `Settings`; контракты репозиториев; `ScanRecordingsUseCase`, `ProcessRecordingUseCase` |
| Data | `data/local`, `data/repository`, `data/settings`, `data/mapper` | Room (`gigastt.db`, схема = ER-диаграмма, `app/schemas/`), DataStore, мапперы Entity ⇄ domain |
| DI | `di/AppContainer` | ручной контейнер (без Hilt) |
| LLM | `LlmEngine`, `LlmStore`, `LlamaBridge`, `cpp/` | генерация, загрузка GGUF, JNI-мост к llama.cpp |
| ASR | `NativeWorker`, `gigastt-uniffi` | распознавание в однопоточном диспетчере |

### Таблицы (Room v1)

`CALL_RECORD` (записи) → `TRANSCRIPTION` + `TRANSCRIPTION_SEGMENT` + `SPEAKER` (расшифровка по репликам) → `SUMMARY`.
Дочерние таблицы удаляются каскадом. Настройки (`audio_dir_uri`, флаги автообработки, согласие) — в DataStore.

---

## 4. Как работают компоненты LLM

| Файл | Роль |
|---|---|
| `app/src/main/cpp/llama_jni.cpp` | JNI-мост: загрузка GGUF, генерация с колбэком на каждый токен, кооперативная отмена |
| `app/src/main/cpp/CMakeLists.txt` | линковка JNI-модуля с предсобранными `libllama.so`/`libggml*.so` |
| `app/src/main/jniLibs/arm64-v8a/` | `libllama.so`, `libggml.so`, `libggml-base.so`, `libggml-cpu.so`, `libc++_shared.so` |
| `LlamaBridge.kt` | Kotlin-обёртка над JNI + `LlamaCallback` |
| `app/src/main/assets/llm-model.json` | `model_id`, имя файла GGUF, URL, размер |
| `LlmStore.kt` | скачивание GGUF с HuggingFace, проверка размера |
| `LlmEngine.kt` | промпт, стриминг токенов, метрики, удержание модели между запросами |

Модель грузится один раз за сессию: `LlmEngine` держит нативный хэндл и переиспользует его
между запросами (второе резюме не перечитывает 1.6 ГБ).

**Промпт.** Шаблон Gemma задаётся явно (`<start_of_turn>user … <start_of_turn>model`),
потому что в GGUF-сборках шаблон в метаданных может отсутствовать. Расшифровка режется до 4000
символов с сохранением хвоста — итог и договорённости обычно в конце разговора.

---

## 5. Почему ушли от MLC LLM (история вопроса)

### 5.1 Что требовалось изначально

Продукт хотел GPU-инференс: MLC LLM заявляет GPU на Android, и изначально интеграция была именно на нём
(`mlc4j` + скомпилированная модельная библиотека Gemma).

### 5.2 Почему OpenCL на Huawei не работает

```
adb shell ls -l /vendor/lib64/libOpenCL.so     → существует, но это загрузчик android::Loader
adb shell cat /system/etc/public.libraries.txt → libOpenCL НЕТ (libvulkan.so — есть)
```

Загрузчику нужны `libcutils/libutils/libbase`, которых нет в `public.libraries.txt`, поэтому
`dlopen("libOpenCL.so")` из приложения невозможен по namespace-политике Android.
**Это ограничение платформы, а не кода приложения.**

### 5.3 Почему не взлетел Vulkan

Главная причина была найдена в самом TVM: функция `find_vulkan()` в `cmake/utils/FindVulkan.cmake`
объявлена как **macro**, а тело macro исполняется в области видимости вызвавшего файла. В Android-ветке
стоял `return()` — он выходил не из macro, а из всего `cmake/modules/Vulkan.cmake`, поэтому
`include(cmake/modules/Vulkan.cmake)` обрывался прямо на вызове `find_vulkan(...)`, и блок
`if(USE_VULKAN)` ниже него (исходники `src/runtime/vulkan/*.cc`, `-DTVM_ENABLE_SPIRV=1`, `-lvulkan`)
**не выполнялся никогда**.

Симптом ровно совпадал с наблюдением:

```
grep USE_VULKAN build/CMakeCache.txt   → USE_VULKAN:ON
nm -D libtvm4j_runtime_packed.so | grep vk   → 0 совпадений
на устройстве: Device API vulkan is not enabled
```

После починки (замена `return()` на `else()` + явные `Vulkan_LIBRARY`/`Vulkan_INCLUDE_DIRS` для Android)
Vulkan реально попадал в `.so`, модель компилировалась в SPIR-V. Но замеры показали, что даже на CPU
первый токен шёл десятки секунд из-за `max_batch_size=80` в модельном конфиге, а на телефоне
загрузка модели вообще не доходила до генерации.

### 5.4 Решение

MLC удалён полностью (`mlc4j/`, `build_mlc_android.sh`, `mlc-app-config.json`, собранные `.so`).
Вместо него — **llama.cpp с CPU-бэкендом**:

- собирается одной командой CMake под NDK (см. §9), без внешних рантаймов и без Python;
- формат GGUF — один файл вместо россыпи шардов;
- предсказуемо работает на любом arm64-устройстве, GPU не требуется;
- измеренная скорость на HED-LX9 — около 7.5 ток/с, резюме за 13–14 с.

`LlmEngine` сохранил прежний интерфейс «расшифровка → текст резюме», поэтому Room/domain не менялись.

---

## 6. Исправленные баги (журнал — полезно знать)

| Симптом | Причина | Решение |
|---|---|---|
| Приложение падало с «произошёл сбой» при «Получить резюме» | ошибка в фоновом потоке не ловилась и убивала процесс | ошибка запоминается и отдаётся вызывающему коду |
| Сообщение всегда списывало вину на `gigastt/onnxruntime` | `failureMessage()` относил любую `LinkageError` к распознаванию | маппинг только для `com.sun.jna`/`uniffi`; иначе корневая причина |
| **Папку приходилось выбирать каждый раз** | разрешение из `ACTION_OPEN_DOCUMENT_TREE` временное | `persistFolderAccess()` + проверка `persistedUriPermissions` при старте |
| После перезапуска — снова онбординг и повторное скачивание | `restoreSession()` требовал готовности **обеих** моделей | папка восстанавливается всегда; модели — отдельным экраном |
| `dlopen failed: .dynamic section header was not found` | `cmake install` копировал `.so` разрежённым | берём `.so` из корня `build/`, а не из `dist/` |
| Резюме «висело» вечно (MLC) | стрим без `stream_options = include_usage` — канал не закрывался | `include_usage` + выход по `usage != null` |
| `CancellationException` ломал движок | `stream.cancel()` в `finally` без `reset()` | `MLCEngine.interrupt()` |
| **`build_mlc_android.sh` падал «нужен sudo» при полном комплекте зависимостей** | проверка sudo стояла до проверки зависимостей | sudo запрашивается только если чего-то реально не хватает |
| **Модель «под Vulkan», а рантайм её не грузит** | `-DUSE_VULKAN=ON` уходил в исходники, а `mlc_llm package` берёт модули из site-packages venv | патч пресета применяется и к исходникам, и к установленному пакету |
| **Vulkan-исходники не попадали в `.so`** (см. §5.3) | `return()` внутри CMake-macro обрывал `include(Vulkan.cmake)` | заменено на `else()` |
| На устройстве модель грузилась «вечно» (MLC) | `max_batch_size=80` в модельном конфиге: prefill считал 80 пустых слотов | перешли на llama.cpp; там батч ограничен контекстом |
| JNI-модуль не находил `libllama.so` при сборке | в `CMakeLists` был неверный относительный путь к `jniLibs` | `${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/arm64-v8a` |
| `no member named use_mmap` | в актуальной ревизии llama.cpp поле заменено на `load_mode` | `LLAMA_LOAD_MODE_MMAP` |

---

## 7. Оптимизация скорости (схема)

Цель — уменьшить время до первого токена (TTFT) и общее время, не теряя качества.

### Уже сделано

| Мера | Эффект |
|---|---|
| `MAX_TOKENS` 512 → **200** | генерация линейна по длине |
| Промпт обрезается до **4000 символов** (`takeLast`) | меньше prefill; сохраняется конец разговора |
| Модель грузится один раз за сессию (хэндл в `LlmEngine`) | второе резюме не перечитывает 1.6 ГБ |
| Держится один `llama_context` с `n_ctx=2048` | KV-кэш не пересоздаётся |
| Стриминг токенов в UI через канал | субъективная отзывчивость |
| Метрики в logcat под тегом `GigaSttSpeed` | `prompt=…ch ttft=…ms total=…ms` |

### Следующие шаги

| Мера | Как |
|---|---|
| Число потоков под ядра | сейчас `cores` в диапазоне 2–6; замерить 4 vs 6 |
| KV-cache в f16 | `type_k/type_v = GGML_TYPE_F16` снижает память под кэш |
| Меньше квантизация | Q4_0/Q3_K_M — ощутимо быстрее при просадке качества |
| Тёплый старт | грузить движок в фоне при открытии записи, а не по нажатию |
| Строже промпт | «3–5 пунктов», `temperature=0.2` |

---

## 8. Тесты

### Юнит-тесты (JVM, без устройства) — 41 шт.

```bash
gradlew :app:testDebugUnitTest
```

Покрывают: слой данных Room (дедупликация по URI, каскады, переиспользование спикеров, транзакции),
склейку слов в реплики, разбор `llm-model.json`, сообщения об ошибках, **промпт локальной модели**
(`LlmPromptTest`: шаблон Gemma, подписи спикеров, обрезка с сохранением хвоста, пустая расшифровка).

### Тесты локальной модели (на устройстве)

```bash
gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=app.gigastt.demo.LocalModelInstrumentedTest
```

| Тест | Что проверяет |
|---|---|
| `a0_diagnosesEngineStartup` | пошаговый журнал: библиотека, файл GGUF, загрузка, TTFT, первые 300 символов |
| `a_weightsAreDownloaded` | веса Gemma на месте |
| `b_reportsGpuCapabilities` | печатает Vulkan/OpenCL — состояние окружения (движку уже не нужно) |
| `c_modelLoadsWithinBudget` | модель поднимается и генерирует |
| `d_summarizesTranscriptOnDevice` | резюме непустое, ≥20 символов, содержит кириллицу |
| `e_secondRequestReusesLoadedModel` | повторный запрос не перезагружает веса |

Диагностический журнал `a0` пишется в файл, его удобно забрать с устройства:

```bash
adb shell run-as app.gigastt.demo cat files/llm_diag.log
```

Полный UI-прогон: `:app:connectedDebugAndroidTest` (см. `AppFlowTest`, `Call2SummaryUiTest`).

---

## 9. Сборка

Нужно: JDK 17+, Android SDK (platform 34), NDK r26+, Rust (для ASR), для LLM — WSL/Linux с cmake/ninja.

```bash
export ANDROID_HOME=$HOME/Android/Sdk
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/android-ndk-r26d

./build_native.sh                # gigastt: libgigastt_uniffi.so + libonnxruntime.so + биндинги
bash build_llama_android.sh      # llama.cpp: libllama/libggml для arm64-v8a + заголовки
gradlew :app:assembleDebug       # -> app/build/outputs/apk/debug/app-debug.apk
```

`build_llama_android.sh` клонирует llama.cpp (если клона нет), собирает под arm64-v8a
с `-DGGML_VULKAN=OFF` (CPU-бэкенд) и раскладывает:

- `app/src/main/jniLibs/arm64-v8a/libllama.so`, `libggml.so`, `libggml-base.so`, `libggml-cpu.so`, `libc++_shared.so`;
- заголовки в `app/src/main/cpp/llama.cpp/`.

JNI-мост (`app/src/main/cpp/llama_jni.cpp`) собирает сама Gradle через `externalNativeBuild`.

### Обязательные проверки артефакта

```bash
# библиотеки на месте и линкуются с нужными зависимостями
readelf -dW app/src/main/jniLibs/arm64-v8a/libllama.so | grep NEEDED   # libggml*, libc++_shared
# JNI-модуль собрался и попал в APK
unzip -l app/build/outputs/apk/debug/app-debug.apk | grep -E "libllama|libllamajni|libggml"
```

---

## 10. Установка и использование

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

1. Запуск → согласие → выбор папки с записями (доступ **сохраняется** между запусками).
2. Загрузка моделей (один раз): распознавание ~305 МБ + Gemma GGUF ~1.6 ГБ, общий прогресс.
3. Открыть запись → распознавание → «Получить резюме».
4. Проверка офлайна: авиарежим и повторить.

> ⚠️ В Android-настройках приложения нужен запас RAM: модель Q4_K_M занимает ~1.6 ГБ
> плюс KV-кэш. На 8 ГБ-устройстве при нехватке памяти систему может выгрузить процесс
> — в этом случае используйте более компактную квантизацию (Q3_K_M).

---

## 11. Диагностика на устройстве

```bash
# крэши нативного/фонового кода
adb logcat -b crash -d | grep -A20 "FATAL\|TVMError"
# ошибки LLM, которые мы ловим сами
adb logcat -s GigaStt:E
# метрики скорости
adb logcat -s GigaSttSpeed:I
# собственный лог llama.cpp
adb logcat -s LlamaJni:I
# пошаговый журнал инструментального теста
adb shell run-as app.gigastt.demo cat files/llm_diag.log
```

---

## 12. Карта проекта

```
app/src/main/java/app/gigastt/demo/
├── MainActivity.kt            # Compose-хост, crash-overlay
├── AppViewModel.kt            # состояние экранов, SAF, оркестрация
├── Call2SummaryApp.kt         # все экраны Compose
├── LlmEngine.kt               # генерация резюме (llama.cpp), метрики
├── LlamaBridge.kt             # JNI-обёртка + LlamaCallback
├── LlmStore.kt                # скачивание GGUF Gemma
├── ModelStore.kt              # скачивание весов ASR
├── Recordings.kt              # аудио-документы SAF, склейка реплик
├── domain/                    # модели, контракты, use cases
├── data/                      # Room, DataStore, мапперы, репозитории
└── di/AppContainer.kt         # ручной DI
app/src/main/cpp/              # JNI-мост к llama.cpp + заголовки
app/src/main/jniLibs/          # предсобранные libllama/libggml (android arm64-v8a)
structure/                     # ER- и sequence-диаграммы (источник истины по архитектуре)
build_native.sh                # ASR: Rust + NDK
build_llama_android.sh         # LLM: сборка llama.cpp под Android
```

---

## 13. Открытые вопросы / риски

1. **GPU:** задача снята — выбран CPU-бэкенд. Если понадобится скорость, llama.cpp умеет Vulkan:
   достаточно собрать с `-DGGML_VULKAN=ON` и положить `libggml-vulkan.so` в `jniLibs`.
2. **Память:** GGUF Q4_K_M ≈ 1.6 ГБ + KV-кэш; на 8 ГБ RAM возможна выгрузка приложения.
3. **Скорость:** ~7.5 ток/с, полное резюме 13–14 с. Целевые значения не зафиксированы.
4. **Качество резюме:** промпт на русском, без few-shot; надо оценить на реальных разговорах.
5. **WorkManager:** диаграммы его предусматривают, но он **не реализован** — сейчас обработка
   идёт из ViewModel.
6. **HarmonyOS 5.1:** китайские Pura 80 — APK не ставится вообще (не наш баг).
