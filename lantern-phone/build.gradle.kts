// Lantern's browsing screens for the phone app: home, "Se alle", title page,
// search and the feedback sheet, drawn from :lantern's view models and
// design tokens. Navigation and playback go through LanternPhoneNavigator,
// which :androidApp implements, so this module never touches upstream files.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
    // Screenshot tests of every screen and row style.
    alias(libs.plugins.paparazzi)
}

android {
    namespace = "io.github.steffenbb.lanterntv.phone"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        minSdk = 24
    }
    buildFeatures {
        compose = true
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
    api(project(":lantern"))
    implementation(project(":android-shared"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.coil.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.kotlinx.coroutines.android)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(kotlin("test"))
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
