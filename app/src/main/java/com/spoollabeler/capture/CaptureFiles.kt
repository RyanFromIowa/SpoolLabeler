package com.spoollabeler.capture

import java.io.File

/** Temporary camera photos live in the app cache and are removed on use and at next startup. */
object CaptureFiles {
    // Older builds could save a RAW .dng beside each JPEG; keep cleaning those up.
    private fun siblingRaw(jpeg: File): File = File(jpeg.parentFile, jpeg.nameWithoutExtension + ".dng")

    fun delete(jpeg: File) {
        jpeg.delete()
        siblingRaw(jpeg).delete()
    }

    fun clear(directory: File) {
        directory.listFiles()?.filter {
            it.isFile && it.name.startsWith("spool-capture-") && it.extension in setOf("jpg", "dng")
        }?.forEach { it.delete() }
    }
}
