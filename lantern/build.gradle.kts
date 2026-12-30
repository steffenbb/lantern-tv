// Lantern's browsing core: lantern-tv-api client, repositories, view models,
// design tokens and strings shared by the phone and TV apps.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    // Screenshot tests of the design tokens and, later, the Lantern screens.
    alias(libs.plugins.paparazzi)
}

val lanternApiUrl = providers.gradleProperty("lantern.apiUrl")
    .orElse(providers.environmentVariable("LANTERN_API_URL"))
    .orElse("https://your-lantern-api.example.com")

android {
    namespace = "io.github.steffenbb.lanterntv.core"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        minSdk = 24
        buildConfigField("String", "LANTERN_API_URL", "\"${lanternApiUrl.get()}\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        isCoreLibraryDesugaringEnabled = true
    }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
    lint {
        lintConfig = rootProject.file("lint.xml")
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":android-shared"))
    // lantern-tv-api's wire models, from the included build in api/.
    api("io.github.steffenbb.lanterntv.api:model")

    implementation(libs.ktor.client.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    api(libs.koin.compose.viewmodel)
    implementation(libs.lifecycle.viewmodel)

    // UI state types and design tokens only.
    api(platform(libs.compose.bom))
    api(libs.compose.runtime)
    api(libs.compose.ui)
    // Easings for the motion tokens.
    implementation(libs.compose.foundation)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(kotlin("test"))
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.junit4)
}
