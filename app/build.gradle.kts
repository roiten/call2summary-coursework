plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "app.gigastt.demo"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.gigastt.demo"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Huawei Pura 80 = arm64. Native libs are built for arm64-v8a only.
        // x86_64 added for the Android emulator (Pixel 6 API 37).
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }

    // Room-схемы кладём в репозиторий: по ним проверяется миграции в тестах.
    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
        arg("room.generateKotlin", "true")
    }

    // JNI-мост к llama.cpp (см. app/src/main/cpp/llama_jni.cpp).
    // Сами библиотеки llama.cpp лежат в jniLibs/arm64-v8a — их кладёт build_llama_android.sh.
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    defaultConfig {
        externalNativeBuild {
            cmake { cppFlags += listOf("-std=c++17") }
        }
    }
}

/**
 * Проверка нативных библиотек до сборки.
 *
 * .so не лежат в git (десятки МБ), их кладут скрипты. Без проверки падает
 * линковка CMake с невнятным сообщением, и разбор занимает лишний час.
 */
val requiredNativeLibs = listOf(
    "libllama.so",
    "libggml.so",
    "libggml-base.so",
    "libggml-cpu.so",
    "libc++_shared.so",
    "libgigastt_uniffi.so",
    "libonnxruntime.so"
)

val verifyNativeLibs by tasks.registering {
    group = "verification"
    description = "Проверяет, что в jniLibs есть библиотеки llama.cpp"
    doLast {
        val abis = listOf("arm64-v8a", "x86_64")
        val missing = abis.flatMap { abi ->
            val dir = file("src/main/jniLibs/$abi")
            requiredNativeLibs.filterNot { dir.resolve(it).isFile }.map { "$abi/$it" }
        }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Нет нативных библиотек в ${'$'}dir: ${'$'}{missing.joinToString()}\n" +
                    "Запустите: bash build_llama_android.sh (и bash build_native.sh для ASR)."
            )
        }
    }
}

tasks.named("preBuild").configure { dependsOn(verifyNativeLibs) }

/**
 * Тесты локальной модели БЕЗ удаления приложения.
 *
 * Почему отдельная задача: `connectedAndroidTest` после прогона **удаляет APK**
 * вместе с данными приложения — то есть со скачанными весами Gemma (~1.7 ГБ).
 * Гонять из-за этого повторную загрузку в 1.7 ГБ — бессмысленная трата времени.
 * Здесь те же тесты идут через `am instrument` на уже установленном приложении,
 * поэтому веса, БД и настройки остаются на месте.
 *
 * Использование:
 *   gradle :app:modelTests
 *   gradle :app:modelTests -PtestClass=app.gigastt.demo.LocalModelInstrumentedTest#c_shortConversationProducesSummary
 */
val modelTests by tasks.registering {
    group = "verification"
    description = "Инструментальные тесты модели через am instrument (данные приложения сохраняются)"
    dependsOn("assembleDebug", "assembleDebugAndroidTest")

    doLast {
        val adb = android.sdkDirectory.resolve("platform-tools/adb").absolutePath
        val appApk = layout.buildDirectory
            .file("outputs/apk/debug/app-debug.apk").get().asFile
        val testApk = layout.buildDirectory
            .file("outputs/apk/androidTest/debug/app-debug-androidTest.apk").get().asFile
        val testClass = (project.findProperty("testClass") as String?)
            ?: "app.gigastt.demo.LocalModelInstrumentedTest"

        fun exec(vararg args: String) {
            project.exec { commandLine(adb, *args) }
        }

        // Понятная ошибка вместо «adb finished with non-zero exit value 1».
        try {
            exec("get-state")
        } catch (offline: Exception) {
            throw GradleException(
                "Нет подключённого устройства или отладка выключена.\n" +
                    "Проверьте `adb devices` и подключите телефон по USB."
            )
        }

        // -r = переустановить без потери данных (веса остаются).
        exec("install", "-r", appApk.absolutePath)
        exec("install", "-r", testApk.absolutePath)
        // Никакого uninstall после прогона — в отличие от connectedAndroidTest.
        exec(
            "shell", "am", "instrument", "-w",
            "-e", "class", testClass,
            "app.gigastt.demo.test/androidx.test.runner.AndroidJUnitRunner"
        )
    }
}

dependencies {
    // Локальный LLM: llama.cpp (JNI + предсобранные .so в jniLibs/arm64-v8a).
    // Модуль mlc4j удалён: на Huawei он не давал ни OpenCL, ни Vulkan.
    // UniFFI Kotlin bindings call libgigastt_uniffi.so through JNA
    // (same versions as gigastt's packaging/android).
    implementation("net.java.dev.jna:jna:5.14.0@aar")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // Слой данных: Room (БД) и DataStore (настройки)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation(platform("androidx.compose:compose-bom:2024.09.02"))
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.5")
    implementation("androidx.navigation:navigation-compose:2.8.2")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.13")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.02"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

