plugins {
    // AGP 9 compiles Kotlin itself ("built-in Kotlin"), so the separate org.jetbrains.kotlin.android plugin is gone.
    // The Compose compiler plugin still comes from Kotlin and sets the Kotlin version used for the build.
    id("com.android.application") version "9.5.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
