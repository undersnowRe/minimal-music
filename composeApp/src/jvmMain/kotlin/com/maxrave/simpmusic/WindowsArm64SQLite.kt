package com.maxrave.simpmusic

import java.nio.file.Files

internal fun configureWindowsArm64SQLite() {
    if (!System.getProperty("os.name").startsWith("Windows")) return
    if (System.getProperty("os.arch") !in setOf("aarch64", "arm64")) return
    val property = "androidx.sqlite.driver.bundled.path"
    if (!System.getProperty(property).isNullOrBlank()) return

    // AndroidX 2.7.1 does not resolve a Windows ARM64 resource on its own.
    val resource = checkNotNull(
        Thread.currentThread().contextClassLoader.getResourceAsStream("natives/windows_arm64/sqliteJni.dll"),
    ) { "Windows ARM64 SQLite JNI library is missing from the application." }
    val directory = Files.createTempDirectory("simpmusic-sqlite-")
    val library = directory.resolve("sqliteJni.dll")
    directory.toFile().deleteOnExit()
    library.toFile().deleteOnExit()
    resource.use { Files.copy(it, library) }
    System.setProperty(property, directory.toString())
}
