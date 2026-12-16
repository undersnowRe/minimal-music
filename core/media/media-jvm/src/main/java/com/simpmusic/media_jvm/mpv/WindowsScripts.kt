package com.simpmusic.media_jvm.mpv

// Embedded playback has its own controls and URL resolver. Avoid LuaJIT
// exceptions crossing the JVM's native exception handler on Windows ARM64.
internal fun disableWindowsScripts(option: (String, String) -> Unit) {
    if (!System.getProperty("os.name").startsWith("Windows")) return
    for (name in listOf("load-scripts", "osc", "load-stats-overlay", "load-osd-console", "load-select", "auto-profiles", "load-positioning")) {
        option(name, "no")
    }
}
