plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
}

kotlin {
    jvmToolchain(17)

    // jvm() is the desktop spike (docs/desktop-minimal-plan.md). commonMain
    // only — there is no desktop render engine in this module yet.
    // Do not add iosArm64() here until an AVFoundation actual exists.
    androidTarget()
    jvm()

    sourceSets {
        commonMain.dependencies {
            api(projects.coreModel)
            api(projects.coreLut)
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation(libs.media3.exoplayer)
            implementation(libs.media3.transformer)
            implementation(libs.media3.effect)
            implementation(libs.media3.common)
            implementation(libs.kotlinx.coroutines.android)
        }
        androidInstrumentedTest.dependencies {
            implementation(libs.junit)
            implementation(libs.androidx.test.runner)
            implementation(libs.androidx.test.rules)
            implementation(libs.androidx.test.ext.junit)
        }
    }
}

android {
    namespace = "tech.filmshift.filmshift.render"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
}
