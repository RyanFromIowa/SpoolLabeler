package com.spoollabeler.capture

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class CaptureFilesTest {
    @Test fun cleanupRemovesPhotosAndOldRawLeftoversButNotUnrelatedFiles() {
        val directory = Files.createTempDirectory("capture-files-test").toFile()
        val names = listOf("spool-capture-pair.jpg", "spool-capture-pair.dng", "spool-capture-orphan.dng", "other.dng", "spool-capture-keep.txt")
        try {
            names.forEach { File(directory, it).writeText("test") }
            CaptureFiles.delete(File(directory, names.first()))
            assertFalse(File(directory, names[0]).exists())
            assertFalse(File(directory, names[1]).exists())
            CaptureFiles.clear(directory)
            assertEquals(setOf("other.dng", "spool-capture-keep.txt"), directory.list()!!.toSet())
        } finally {
            directory.listFiles()?.forEach { it.delete() }
            directory.delete()
        }
    }
}
