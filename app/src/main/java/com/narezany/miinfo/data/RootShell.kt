package com.narezany.miinfo.data

import java.io.File
import java.util.concurrent.TimeUnit

/** Result of checking/using root access. */
enum class RootStatus(val label: String) {
    DISABLED("Выключен"),
    UNAVAILABLE("su не найден"),
    GRANTED("Доступ получен"),
    DENIED("Доступ не предоставлен"),
}

/**
 * Small helper around `su -c`. Used only when the user explicitly enables root mode.
 * Every command has a timeout so a hanging su prompt can never block the UI thread.
 */
class RootShell {
    private var suChecked: Boolean = false
    private var suPresent: Boolean = false

    fun hasSuBinary(): Boolean {
        if (suChecked) return suPresent
        suChecked = true
        val candidates = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/vendor/bin/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su",
        )
        val inPaths = candidates.any { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
        val fromEnv = (System.getenv("PATH") ?: "").split(':')
            .asSequence()
            .filter { it.isNotBlank() }
            .any { dir -> runCatching { File(dir, "su").exists() }.getOrDefault(false) }
        suPresent = inPaths || fromEnv
        return suPresent
    }

    fun probe(): RootStatus {
        if (!hasSuBinary()) return RootStatus.UNAVAILABLE
        val output = run("id")
        return if (output?.contains("uid=0") == true) RootStatus.GRANTED else RootStatus.DENIED
    }

    fun run(command: String, timeoutSeconds: Long = 6L): String? {
        return runCatching {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            runCatching { process.outputStream.close() }
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@runCatching null
            }
            val text = process.inputStream.bufferedReader().use { it.readText() }
            if (process.exitValue() == 0) text.trim().takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }

    /** Reads several files with a single su invocation. Missing/unreadable files are skipped. */
    fun readFiles(paths: List<String>, timeoutSeconds: Long = 8L): Map<String, String> {
        if (paths.isEmpty()) return emptyMap()
        val script = paths.joinToString(" ; ") { path ->
            val quoted = shellQuote(path)
            "echo '===MIINFO:$path===' ; cat $quoted 2>/dev/null"
        }
        val output = run(script, timeoutSeconds) ?: return emptyMap()
        val result = linkedMapOf<String, String>()
        var current: String? = null
        val buffer = StringBuilder()
        fun flush() {
            val key = current
            if (key != null) {
                val value = buffer.toString().trim()
                if (value.isNotEmpty()) result[key] = value
            }
            buffer.clear()
        }
        for (line in output.lineSequence()) {
            if (line.startsWith("===MIINFO:") && line.endsWith("===")) {
                flush()
                current = line.removePrefix("===MIINFO:").removeSuffix("===")
            } else if (current != null) {
                if (buffer.isNotEmpty()) buffer.append('\n')
                buffer.append(line)
            }
        }
        flush()
        return result
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
