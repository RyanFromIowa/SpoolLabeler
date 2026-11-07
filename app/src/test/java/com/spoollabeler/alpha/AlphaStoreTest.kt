package com.spoollabeler.alpha

import com.spoollabeler.capture.CaptureFiles
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AlphaStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private val root: File get() = File(temporary.root, "samples")
    private fun store() = AlphaStore(root)
    private fun capture(name: String = "photo", raw: Boolean = false): File {
        val directory = File(temporary.root, "cache").apply { mkdirs() }
        return File(directory, "spool-capture-" + name + ".jpg").apply {
            writeBytes(byteArrayOf(0, 12, 34, 56, -1, -2) + name.toByteArray())
            if (raw) CaptureFiles.rawFor(this).writeBytes(byteArrayOf(90, 0, -1, 34))
        }
    }
    private fun rejects(action: () -> Unit) { assertTrue("Operation must reject this state", runCatching(action).isFailure) }
    private fun ready(store: AlphaStore): AlphaSample {
        val sample = store.start("Test phone", "alpha-test")
        store.attach(sample.id, AlphaRole.LABEL, capture("label"), "camera 0; JPEG")
        store.approve(sample.id, AlphaRole.LABEL)
        store.attach(sample.id, AlphaRole.STATION, capture("station", true), "camera 0; RAW+JPEG")
        return store.approve(sample.id, AlphaRole.STATION)
    }
    private fun zipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                entries[entry.name] = input.readBytes()
            }
        }
        return entries
    }

    @Test fun emptyCollectionDoesNotCreateDirectories() {
        assertTrue(store().samples().isEmpty())
        assertFalse(root.exists())
        rejects { store().export(ByteArrayOutputStream()) }
    }

    @Test fun restartResumesOneNumberedDraft() {
        val first = store().start("Pixel", "0.6.0-alpha")
        assertEquals(1, first.number)
        assertEquals("Sample 001", first.title)
        assertFalse(first.saved)
        assertFalse(first.ready)
        val restarted = store().start("Other phone", "other version")
        assertEquals(first, restarted)
        assertEquals(listOf(first), store().samples())
    }

    @Test fun cameraCacheCleanupDoesNotDeleteDurableOriginalsOrRaw() {
        val store = store()
        val sample = store.start("Pixel", "alpha")
        val source = capture("label", true)
        val jpegBytes = source.readBytes()
        val rawBytes = CaptureFiles.rawFor(source).readBytes()
        store.attach(sample.id, AlphaRole.LABEL, source, "back camera 0")
        CaptureFiles.clear(source.parentFile!!)
        val photo = store().samples().single().photos.getValue(AlphaRole.LABEL)
        assertArrayEquals(jpegBytes, photo.jpeg.readBytes())
        assertArrayEquals(rawBytes, photo.raw!!.readBytes())
        assertEquals("back camera 0", photo.camera)
        assertFalse(photo.approved)
        assertNotNull(photo.capturedAt)
    }

    @Test fun stationRequiresApprovedLabelAndCompletionRequiresBothReviews() {
        val store = store()
        val sample = store.start("phone", "alpha")
        rejects { store.complete(sample.id) }
        rejects { store.approve(sample.id, AlphaRole.LABEL) }
        rejects { store.attach(sample.id, AlphaRole.STATION, capture(), "camera") }
        store.attach(sample.id, AlphaRole.LABEL, capture("label"), "camera")
        rejects { store.attach(sample.id, AlphaRole.STATION, capture("station"), "camera") }
        store.approve(sample.id, AlphaRole.LABEL)
        store.attach(sample.id, AlphaRole.STATION, capture("station"), "camera")
        rejects { store.complete(sample.id) }
        store.approve(sample.id, AlphaRole.STATION)
        assertTrue(store.complete(sample.id).saved)
    }

    @Test fun savedPairsAreImmutableAndNextSpoolHasAnotherIdAndNumber() {
        val store = store()
        val sample = ready(store)
        val saved = store.complete(sample.id)
        rejects { store.attach(saved.id, AlphaRole.LABEL, capture("replacement"), "camera") }
        rejects { store.approve(saved.id, AlphaRole.STATION) }
        rejects { store.discardDraft(saved.id) }
        assertEquals(saved, store().samples().single())
        val next = store.start("phone", "alpha")
        assertEquals(2, next.number)
        assertNotEquals(saved.id, next.id)
        assertEquals(listOf(saved, next), store().samples())
    }

    @Test fun retakeUsesNewFilesAndRequiresReviewOfBothSidesAgain() {
        val store = store()
        val sample = ready(store)
        val previous = sample.photos.getValue(AlphaRole.LABEL)
        val station = sample.photos.getValue(AlphaRole.STATION)
        val replacement = store.attach(sample.id, AlphaRole.LABEL, capture("replacement", true), "camera")
        val current = replacement.photos.getValue(AlphaRole.LABEL)
        assertNotEquals(previous.jpeg, current.jpeg)
        assertFalse(previous.jpeg.exists())
        assertTrue(current.jpeg.exists())
        assertTrue(current.raw!!.exists())
        assertTrue(station.jpeg.exists())
        assertFalse(replacement.ready)
        assertFalse(replacement.photos.getValue(AlphaRole.STATION).approved)
        rejects { store.approve(sample.id, AlphaRole.STATION) }
        store.approve(sample.id, AlphaRole.LABEL)
        assertTrue(store.approve(sample.id, AlphaRole.STATION).ready)
    }

    @Test fun stationRetakeRemovesOldRawCompanionWithoutChangingLabel() {
        val store = store()
        val sample = ready(store)
        val previous = sample.photos.getValue(AlphaRole.STATION)
        val updated = store.attach(sample.id, AlphaRole.STATION, capture("jpeg-only"), "camera")
        assertFalse(previous.jpeg.exists())
        assertFalse(previous.raw!!.exists())
        assertNull(updated.photos.getValue(AlphaRole.STATION).raw)
        assertEquals(sample.photos[AlphaRole.LABEL], updated.photos[AlphaRole.LABEL])
        assertFalse(updated.ready)
    }

    @Test fun emptyCapturesCannotReplaceExistingPhotos() {
        val store = store()
        val sample = ready(store)
        val source = capture("empty").apply { writeBytes(byteArrayOf()) }
        rejects { store.attach(sample.id, AlphaRole.LABEL, source, "camera") }
        val incompleteRaw = capture("empty-raw").apply { CaptureFiles.rawFor(this).writeBytes(byteArrayOf()) }
        rejects { store.attach(sample.id, AlphaRole.STATION, incompleteRaw, "camera") }
        assertEquals(sample, store().samples().single())
        assertTrue(sample.photos.values.all { it.jpeg.isFile })
    }

    @Test fun failedMetadataCommitPreservesPreviouslyReviewedPair() {
        val store = store()
        val sample = ready(store)
        File(root, sample.id + "/sample.properties.tmp").mkdir()
        rejects { store.attach(sample.id, AlphaRole.STATION, capture("new-shot", true), "camera") }
        assertEquals(sample, store().samples().single())
        assertEquals(3, File(root, sample.id).listFiles()!!.count { it.extension in setOf("jpg", "dng") })
    }

    @Test fun exportContainsByteIdenticalOriginalsIndexAndMetadata() {
        val store = store()
        val sample = store.complete(ready(store).id)
        val output = ByteArrayOutputStream()
        assertEquals(1, store.export(output))
        val entries = zipEntries(output.toByteArray())
        val index = String(entries.getValue("index.csv"), Charsets.UTF_8)
        assertEquals(4, index.split('\n').size)
        assertTrue(index.contains("\"saved\""))
        assertTrue(index.contains("\"label\""))
        assertTrue(index.contains("\"station\""))
        for (photo in sample.photos.values) {
            for (file in listOfNotNull(photo.jpeg, photo.raw)) {
                val path = "samples/" + sample.id + "/" + file.name
                assertTrue(index.contains(path))
                assertArrayEquals(file.readBytes(), entries.getValue(path))
            }
        }
        val metadata = "samples/" + sample.id + "/sample.properties"
        assertArrayEquals(File(root, sample.id + "/sample.properties").readBytes(), entries.getValue(metadata))
        assertTrue(entries.containsKey("README.txt"))
        assertEquals(sample, store().samples().single())
    }

    @Test fun draftExportIncludesUnapprovedPhotoAndEscapesMetadata() {
        val store = store()
        val sample = store.start("Phone, \"quoted\"", "alpha")
        store.attach(sample.id, AlphaRole.LABEL, capture(), "camera")
        val output = ByteArrayOutputStream()
        store.export(output)
        val index = String(zipEntries(output.toByteArray()).getValue("index.csv"), Charsets.UTF_8)
        assertTrue(index.contains("\"draft\""))
        assertTrue(index.contains("\"false\""))
        assertTrue(index.contains("\"Phone, \"\"quoted\"\"\""))
        assertTrue(index.endsWith("\n"))
    }

    @Test fun failedExportLeavesAllOriginalsAndRecordUntouched() {
        val store = store()
        val sample = store.complete(ready(store).id)
        val output = object : OutputStream() {
            override fun write(value: Int) { throw IOException("Destination is full") }
        }
        rejects { store.export(output) }
        assertEquals(sample, store().samples().single())
        assertTrue(sample.photos.values.all { it.jpeg.length() > 0 })
    }

    @Test fun onlyUnfinishedPairCanBeDiscardedAndPathsAreConfined() {
        val store = store()
        val saved = store.complete(ready(store).id)
        val draft = store.start("phone", "alpha")
        store.attach(draft.id, AlphaRole.LABEL, capture("draft"), "camera")
        rejects { store.discardDraft("../") }
        rejects { store.discardDraft(saved.id) }
        store.discardDraft(draft.id)
        assertEquals(listOf(saved), store().samples())
        assertFalse(File(root, draft.id).exists())
    }
}

