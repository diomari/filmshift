plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidLibrary) apply false
}

// scripts/test.sh --filter passes one --tests pattern to every module at once.
// Gradle's default is to fail a module whose tests none of the patterns match,
// so filtering to a single class made the other four modules error out and no
// filtered run ever succeeded.
//
// The trade-off: a typo'd filter now silently runs nothing instead of erroring.
// Gradle offers no per-invocation switch for this, and a filter that matches
// nothing is visible in the output anyway ("0 tests"), whereas the broken
// behaviour made the feature unusable.
subprojects {
    tasks.withType<Test>().configureEach {
        filter.isFailOnNoMatchingTests = false
    }
}
