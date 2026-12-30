buildscript {
    dependencies {
        // Version de Kotlin utilisée par la prise en charge intégrée du plugin Android.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
