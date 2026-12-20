package com.balsikandar.crashreporter.utils

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.concurrent.TimeUnit

/** Restrict the list, deep links and migration to the same set of private diagnostics. */
internal object ReportFiles {
    private val retention = TimeUnit.DAYS.toMillis(7)

    private fun isReport(file: File) =
        (file.name.endsWith("_crash.txt") || file.name.endsWith("_exception.txt")) &&
            Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)

    fun isCurrent(file: File, directory: File, now: Long): Boolean {
        return file.parentFile == directory && '\u0000' !in file.name && isReport(file) && file.lastModified() >= now - retention
    }

    @JvmStatic
    fun prune(source: File, destination: File, now: Long) {
        if (Files.isSymbolicLink(source.toPath())) return
        for (file in source.listFiles().orEmpty()) {
            if (!isReport(file)) continue
            val modified = file.lastModified()
            if (modified < now - retention) {
                file.delete()
            } else if (source != destination) {
                // Keep the original until a complete private copy exists with the original date.
                val target = File(destination, file.name)
                if (target.exists()) continue
                try {
                    val temp = File.createTempFile("migration-", ".tmp", destination)
                    try {
                        file.copyTo(temp, overwrite = true)
                        if (temp.setLastModified(modified) && temp.renameTo(target)) file.delete()
                    } finally {
                        temp.delete()
                    }
                } catch (_: IOException) {
                    // Retry when app-specific external storage becomes available again.
                }
            }
        }
    }
}
