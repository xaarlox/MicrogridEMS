import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

/*
 * Release signing (task 27). Secrets are NEVER committed:
 *  - locally they are read from keystore.properties in the project root (listed in .gitignore);
 *  - on CI they come from environment variables filled from GitHub Secrets.
 * Without them the release build is still assembled, but unsigned.
 */
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun signingValue(property: String, env: String): String? =
    keystoreProperties.getProperty(property) ?: System.getenv(env)

val releaseStoreFile = signingValue("storeFile", "MICROGRID_KEYSTORE_PATH")

android {
    namespace = "com.xaarlox.microgrid_ems"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.xaarlox.microgrid_ems"
        minSdk = 24
        // Google Play: since 31.08.2026 new apps and updates must target Android 16 (API 36)
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (releaseStoreFile != null) {
                storeFile = file(releaseStoreFile)
                storePassword = signingValue("storePassword", "MICROGRID_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "MICROGRID_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "MICROGRID_KEY_PASSWORD")
            }
        }
    }

    // Two environments (task 27): "dev" can be installed next to "prod" and logs network bodies
    flavorDimensions += "environment"
    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            buildConfigField("boolean", "VERBOSE_LOGGING", "true")
        }
        create("prod") {
            dimension = "environment"
            buildConfigField("boolean", "VERBOSE_LOGGING", "false")
        }
    }

    buildTypes {
        debug {
            // Task 25: JaCoCo coverage built into AGP
            // ./gradlew createProdDebugUnitTestCoverageReport (JVM tests)
            // ./gradlew createProdDebugAndroidTestCoverageReport (instrumented tests on a device)
            enableUnitTestCoverage = true
            enableAndroidTestCoverage = true
        }
        release {
            // AGP 9.3+ DSL: R8 code shrinking + obfuscation + optimized resource shrinking.
            // Project keep rules: src/main/keepRules/rules.keep
            optimization {
                enable = true
            }
            signingConfig =
                if (releaseStoreFile != null) signingConfigs.getByName("release") else null
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // Disables system animations on the test device: Compose UI tests become stable on CI
        animationsDisabled = true
        unitTests {
            // android.util.Log & co. return defaults instead of throwing in JVM tests
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    // Jetpack Compose + Material 3
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons.extended)

    // Architecture components: ViewModel, Lifecycle, Navigation
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Networking: Retrofit + OkHttp
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp.logging)

    implementation(libs.kotlinx.coroutines.android)

    // Unit tests (JVM)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    // Instrumented tests (in-memory Room, Compose UI)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}