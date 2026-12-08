plugins { kotlin("jvm") version "2.4.21" }
repositories { mavenCentral() }
dependencies {
    testImplementation(kotlin("test-junit"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
}
// Compile the production files and their tests directly, without copies or app-only dependencies.
sourceSets.test {
    kotlin.setSrcDirs(listOf(
        "../composeApp/src/commonMain/kotlin",
        "../composeApp/src/jvmTest/kotlin",
        "../core/service/aiService/src/commonMain/kotlin",
        "../core/service/aiService/src/commonTest/kotlin",
    ))
    kotlin.include(
        "**/TranslationRequestCache.kt", "**/TranslationRequestCacheTest.kt",
        "**/TranslationValidation.kt", "**/TranslationValidationTest.kt",
    )
}
tasks.test { testLogging { events("passed", "failed", "skipped") } }
