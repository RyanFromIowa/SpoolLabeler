package com.spoollabeler.capture

import java.io.File

object CaptureFiles {
    fun rawFor(jpeg: File): File = File(jpeg.parentFile, jpeg.nameWithoutExtension + ".dng")

    fun delete(jpeg: File) {
        jpeg.delete()
        rawFor(jpeg).delete()
    }

    fun clear(directory: File) {
        directory.listFiles()?.filter {
            it.isFile && it.name.startsWith("spool-capture-") && it.extension in setOf("jpg", "dng")
        }?.forEach { it.delete() }
    }
}

class CaptureProgress(private val expectsRaw: Boolean) {
    private var jpegSaved = false
    private var rawSaved = false
    private var finished = false

    fun saved(raw: Boolean): Boolean {
        if (finished) return false
        if (raw) rawSaved = true else jpegSaved = true
        if (!jpegSaved || (expectsRaw && !rawSaved)) return false
        finished = true
        return true
    }

    fun fail(): Boolean {
        if (finished) return false
        finished = true
        return true
    }
}
