plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(17)

    // v1 is Android-only; UI code still lives in commonMain so adding an iOS
    // target later is a target addition, not a rewrite.
    androidTarget()

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(libs.phosphor.icon)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.revenuecat.purchases.core)
            implementation(projects.coreModel)
            implementation(projects.coreLut)
            implementation(projects.render)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.media3.ui)
            implementation(libs.media3.exoplayer)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.revenuecat.purchases.ui)
        }
        getByName("androidUnitTest").dependencies {
            implementation(libs.junit)
            implementation(libs.kotlinx.coroutines.test)
        }
        androidInstrumentedTest.dependencies {
            implementation(libs.junit)
            implementation(libs.androidx.test.runner)
            implementation(libs.androidx.test.rules)
            implementation(libs.androidx.test.ext.junit)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

/**
 * Bundle the generated .cube LUTs as app assets.
 *
 * Synced from the repo's assets/luts rather than kept as a second copy under
 * src/: tools/lutgen rewrites those files on every run, and a duplicate would
 * drift the moment someone regenerated without remembering to copy. Sync (not
 * Copy) so a look deleted from looks.py also leaves the APK.
 *
 * Pointing the asset srcDir straight at assets/ was the obvious alternative and
 * is wrong — it would also ship preview.jpg and the preview sheet, about 2 MB of
 * contact sheets in a 6 MB app.
 */
abstract class BundleLutsTask @javax.inject.Inject constructor(
    private val fs: FileSystemOperations
) : DefaultTask() {

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    /** Reference frame the LUT shelf thumbnails are rendered from. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val thumbSource: RegularFileProperty

    /** The assets ROOT. Files land in <root>/luts, so they package as assets/luts. */
    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun run() {
        // sync, not copy: a look deleted from looks.py must also leave the APK.
        // Scoped to the luts subdirectory so it does not delete the thumbnail
        // source sitting beside it.
        fs.sync {
            from(sourceDir) { include("*.cube") }
            into(outputDir.dir("luts"))
        }
        fs.copy {
            from(thumbSource)
            into(outputDir)
        }
    }
}

val bundleLuts = tasks.register<BundleLutsTask>("bundleLuts") {
    sourceDir.set(rootProject.layout.projectDirectory.dir("assets/luts"))
    thumbSource.set(rootProject.layout.projectDirectory.file("assets/lut-thumb-source.jpg"))
}

/**
 * Registered through AGP's generated-source API rather than as a plain asset
 * srcDir.
 *
 * `assets.srcDir(taskProvider)` looks like it works and does not: it registers
 * the directory but creates no task dependency, so assembleDebug never runs the
 * task and silently packages whatever was left in the staging directory from a
 * previous build. That shipped stale LUTs to a device here and cost a confusing
 * debugging session — the fix was already in the repo and the APK still had the
 * old files. addGeneratedSourceDirectory wires every consumer, lint included.
 */
androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            bundleLuts, BundleLutsTask::outputDir
        )
    }
}

android {
    namespace = "tech.filmshift.filmshift"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "tech.filmshift.filmshift"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Debug-signed so the release build can actually be installed and
            // smoke-tested; a real signing config belongs in CI, not the repo.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}
