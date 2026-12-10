import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Подпись релиза: keystore.properties (локально) или переменные окружения (GitHub Actions)
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val releaseStore: String? = keystoreProps.getProperty("storeFile") ?: System.getenv("ILLUSION_KEYSTORE")

android {
    namespace = "com.illusion.messenger"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.illusion.messenger"
        minSdk = 26
        targetSdk = 34
        // При КАЖДОМ обновлении увеличивайте versionCode на 1 и меняйте versionName
        versionCode = 102
        versionName = "2.5.79"
        // Куда приложение смотрит за обновлениями.
        // В GitHub Actions подставляется автоматически (переменная GITHUB_REPOSITORY = «логин/репозиторий»).
        // Отдельный публичный репозиторий для релизов — переменная ILLUSION_RELEASES_REPO.
        // Для локальной сборки — строка illusion.repo=логин/illusion в gradle.properties.
        val repo = System.getenv("ILLUSION_RELEASES_REPO")?.takeIf { it.isNotBlank() }
            ?: System.getenv("GITHUB_REPOSITORY")
            ?: (project.findProperty("illusion.repo") as String?)
            ?: "YOUR_GITHUB/illusion"
        buildConfigField("String", "UPDATE_URL", "\"https://api.github.com/repos/$repo/releases/latest\"")
    }

    signingConfigs {
        create("release") {
            if (releaseStore != null) {
                storeFile = file(releaseStore)
                storePassword = keystoreProps.getProperty("storePassword") ?: System.getenv("ILLUSION_KEYSTORE_PASSWORD")
                keyAlias = keystoreProps.getProperty("keyAlias") ?: System.getenv("ILLUSION_KEY_ALIAS")
                keyPassword = keystoreProps.getProperty("keyPassword") ?: System.getenv("ILLUSION_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (releaseStore != null) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Vosk (распознавание речи) тянет нативные .so через JNA — без этого иногда конфликт при упаковке APK.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // WebRTC для звонков (сборка Google WebRTC, опубликованная Stream в Maven Central)
    implementation("io.getstream:stream-webrtc-android:1.3.10")
    // WebSocket-клиент для связи через сервер-посредник
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Vosk — офлайн-распознавание речи (расшифровка голосовых сообщений в текст прямо на устройстве,
    // без интернета и без отправки аудио на сторонние серверы). JNA нужна Vosk для вызова нативной библиотеки.
    implementation("com.alphacephei:vosk-android:0.3.47")
    implementation("net.java.dev.jna:jna:5.13.0@aar")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
