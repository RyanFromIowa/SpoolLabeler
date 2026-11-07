package com.spoollabeler.alpha

import com.spoollabeler.capture.CaptureFiles
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.Properties
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class AlphaRole(val key: String, val title: String) { LABEL("label", "Label"), STATION("station", "Station") }

data class AlphaPhoto(
    val jpeg: File,
    val raw: File?,
    val capturedAt: Instant,
    val camera: String,
    val approved: Boolean,
)

data class AlphaSample(
    val id: String,
    val number: Int,
    val createdAt: Instant,
    val savedAt: Instant?,
    val device: String,
    val appVersion: String,
    val photos: Map<AlphaRole, AlphaPhoto>,
) {
    val saved: Boolean get() = savedAt != null
    val ready: Boolean get() = AlphaRole.entries.all { photos[it]?.approved == true }
    val title: String get() = "Sample " + number.toString().padStart(3, '0')
}

class AlphaStore(private val root: File) {
    @Synchronized fun samples(): List<AlphaSample> {
        if (!root.exists()) return emptyList()
        return requireNotNull(root.listFiles()) { "Could not read alpha storage." }
            .filter { it.isDirectory && File(it, "sample.properties").isFile }
            .map { read(it.name) }.sortedBy { it.number }
    }

    @Synchronized fun start(device: String, appVersion: String): AlphaSample {
        val existing = samples()
        existing.firstOrNull { !it.saved }?.let { return it }
        check(root.isDirectory || root.mkdirs()) { "Could not create alpha storage. Check free space." }
        val id = UUID.randomUUID().toString()
        val directory = directory(id)
        check(directory.mkdir()) { "Could not start a sample. Check free space." }
        val sample = AlphaSample(id, (existing.maxOfOrNull { it.number } ?: 0) + 1, Instant.now(), null, device, appVersion, emptyMap())
        try {
            write(sample)
        } catch (failure: Exception) {
            directory.deleteRecursively()
            throw failure
        }
        return sample
    }

    @Synchronized fun attach(id: String, role: AlphaRole, source: File, camera: String): AlphaSample {
        val sample = read(id)
        check(!sample.saved) { "Saved pairs cannot be overwritten." }
        check(role == AlphaRole.LABEL || sample.photos[AlphaRole.LABEL]?.approved == true) { "Review and approve the label photo first." }
        require(source.isFile && source.length() > 0) { "The captured JPEG is empty or missing. Retake it." }
        val rawSource = CaptureFiles.rawFor(source).takeIf { it.exists() }
        require(rawSource == null || rawSource.isFile && rawSource.length() > 0) { "The RAW companion is incomplete. Retake, or use JPEG only." }
        val prefix = role.key + "-" + UUID.randomUUID()
        val jpeg = File(directory(id), prefix + ".jpg")
        val raw = rawSource?.let { File(directory(id), prefix + ".dng") }
        val photo = AlphaPhoto(jpeg, raw, Instant.now(), camera, false)
        var photos = sample.photos + (role to photo)
        if (role == AlphaRole.LABEL) photos[AlphaRole.STATION]?.let { photos = photos + (AlphaRole.STATION to it.copy(approved = false)) }
        val updated = sample.copy(photos = photos)
        try {
            copySynced(source, jpeg)
            if (raw != null) copySynced(rawSource, raw)
            write(updated)
        } catch (failure: Exception) {
            jpeg.delete()
            raw?.delete()
            throw failure
        }
        sample.photos[role]?.let { previous ->
            previous.jpeg.delete()
            previous.raw?.delete()
        }
        return updated
    }

    @Synchronized fun approve(id: String, role: AlphaRole): AlphaSample {
        val sample = read(id)
        check(!sample.saved) { "Saved pairs cannot be edited." }
        check(role == AlphaRole.LABEL || sample.photos[AlphaRole.LABEL]?.approved == true) { "Keep the label photo before reviewing the station photo." }
        val photo = requireNotNull(sample.photos[role]) { "Take the photo first." }
        val updated = sample.copy(photos = sample.photos + (role to photo.copy(approved = true)))
        write(updated)
        return updated
    }

    @Synchronized fun complete(id: String): AlphaSample {
        val sample = read(id)
        check(!sample.saved && sample.ready) { "Review and approve both photos before saving the pair." }
        val updated = sample.copy(savedAt = Instant.now())
        write(updated)
        return updated
    }

    @Synchronized fun discardDraft(id: String) {
        check(!read(id).saved) { "Saved pairs cannot be discarded." }
        check(directory(id).deleteRecursively()) { "Could not remove the unfinished sample." }
    }

    @Synchronized fun export(output: OutputStream): Int {
        val records = samples()
        require(records.isNotEmpty()) { "There are no samples to export yet." }
        ZipOutputStream(output.buffered()).use { zip ->
            val index = StringBuilder()
            index.append("sample_id,sample_number,status,created_at,saved_at,device,app_version,role,approved,captured_at,camera,jpeg,raw\n")
            for (sample in records) {
                val prefix = "samples/" + sample.id + "/"
                zip.putNextEntry(ZipEntry(prefix + "sample.properties"))
                File(directory(sample.id), "sample.properties").inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                for (role in AlphaRole.entries) {
                    val photo = sample.photos[role]
                    val fields = listOf(sample.id, sample.number.toString(), if (sample.saved) "saved" else "draft", sample.createdAt.toString(), sample.savedAt?.toString().orEmpty(), sample.device, sample.appVersion, role.key, photo?.approved?.toString().orEmpty(), photo?.capturedAt?.toString().orEmpty(), photo?.camera.orEmpty(), photo?.let { prefix + it.jpeg.name }.orEmpty(), photo?.raw?.let { prefix + it.name }.orEmpty())
                    index.append(fields.joinToString(",") { csv(it) }).append('\n')
                    if (photo != null) {
                        for (file in listOfNotNull(photo.jpeg, photo.raw)) {
                            zip.putNextEntry(ZipEntry(prefix + file.name))
                            file.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
            }
            zip.putNextEntry(ZipEntry("index.csv"))
            zip.write(index.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("README.txt"))
            zip.write("Spool Labeler alpha collection v1\nOriginal JPEG/DNG bytes; display previews are not exported.\nindex.csv links each sample's label and station photos. Draft/unapproved photos are identified.\nManufacturer labels are comparison evidence, not exact color measurements. No AI naming or printing was run.\n".toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return records.size
    }

    private fun read(id: String): AlphaSample {
        val directory = directory(id)
        val properties = Properties().apply { File(directory, "sample.properties").inputStream().use { load(it) } }
        check(properties.getProperty("schema_version") == "1" && properties.getProperty("id") == id) { "Unrecognized alpha record. Keep the data and report this error." }
        val photos = AlphaRole.entries.mapNotNull { role ->
            val name = properties.getProperty(role.key + ".jpeg") ?: return@mapNotNull null
            fun photoFile(filename: String): File {
                require(Regex(role.key + "-[0-9a-f-]{36}\\.(jpg|dng)").matches(filename)) { "Invalid photo filename." }
                val file = File(directory, filename)
                check(file.isFile && file.length() > 0) { "A saved photo is missing or empty: " + filename }
                return file
            }
            role to AlphaPhoto(photoFile(name), properties.getProperty(role.key + ".raw")?.let(::photoFile), Instant.parse(properties.getProperty(role.key + ".captured_at")), properties.getProperty(role.key + ".camera", "unknown"), properties.getProperty(role.key + ".approved") == "true")
        }.toMap()
        return AlphaSample(id, properties.getProperty("number").toInt(), Instant.parse(properties.getProperty("created_at")), properties.getProperty("saved_at")?.let(Instant::parse), properties.getProperty("device"), properties.getProperty("app_version"), photos)
    }

    private fun write(sample: AlphaSample) {
        val properties = Properties().apply {
            setProperty("schema_version", "1")
            setProperty("id", sample.id)
            setProperty("number", sample.number.toString())
            setProperty("created_at", sample.createdAt.toString())
            sample.savedAt?.let { setProperty("saved_at", it.toString()) }
            setProperty("device", sample.device)
            setProperty("app_version", sample.appVersion)
            for ((role, photo) in sample.photos) {
                setProperty(role.key + ".jpeg", photo.jpeg.name)
                photo.raw?.let { setProperty(role.key + ".raw", it.name) }
                setProperty(role.key + ".captured_at", photo.capturedAt.toString())
                setProperty(role.key + ".camera", photo.camera)
                setProperty(role.key + ".approved", photo.approved.toString())
            }
        }
        val directory = directory(sample.id)
        val pending = File(directory, "sample.properties.tmp")
        FileOutputStream(pending).use { output -> properties.store(output, "Spool Labeler alpha"); output.fd.sync() }
        val destination = File(directory, "sample.properties").toPath()
        try {
            Files.move(pending.toPath(), destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(pending.toPath(), destination, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun directory(id: String): File {
        require(UUID.fromString(id).toString() == id) { "Invalid sample ID." }
        val parent = root.canonicalFile
        val directory = File(parent, id).canonicalFile
        require(directory.parentFile == parent) { "Sample path leaves alpha storage." }
        return directory
    }

    private fun copySynced(source: File, destination: File) {
        source.inputStream().use { input ->
            FileOutputStream(destination).use { output -> input.copyTo(output); output.fd.sync() }
        }
    }

    private fun csv(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
}
