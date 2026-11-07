package com.spoollabeler.ai

import com.spoollabeler.domain.LabelPhotoDraft
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayOutputStream

class LabelPhotoClient(
    private val config: AiConfiguration = AiConfiguration(),
    private val apiKey: String? = null,
) {
    constructor(endpoint: URL) : this(AiConfiguration(endpoint = endpoint.toString()))

    fun read(imageBase64: String): LabelPhotoDraft = LabelPhotoProtocol.response(send(LabelPhotoProtocol.request(config, imageBase64).toString()), config)

    fun testConnection(): String {
        val text = LabelPhotoProtocol.responseText(send(LabelPhotoProtocol.request(config).toString()), config)
        require(text.trim().trimEnd('.') == "OK") { "The model responded, but did not follow the connection test. Check its server/system preset." }
        return "Connection works. Text-only test; no photo sent. Image support still depends on the selected model."
    }

    private fun send(payload: String): String {
        val endpoint = config.requestUrl()
        config.validateKey(apiKey)
        require(config.service !in setOf(AiService.CLAUDE, AiService.OPENAI) || !apiKey.isNullOrBlank()) { "Add an API key in AI settings." }
        val bytes = payload.toByteArray(Charsets.UTF_8)
        require(bytes.size <= 6_000_000) { "Prepared photo is too large to send. Retake the label closer." }
        val connection = endpoint.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 180_000
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(bytes.size)
            LabelPhotoProtocol.headers(config, apiKey).forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.outputStream.use { it.write(bytes) }
            val status = connection.responseCode
            require(status == 200) { "AI returned HTTP $status. Check API URL, format, model, key and quota in AI settings. No automatic retry or print." }
            return connection.inputStream.use { input ->
                val response = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(response.size() + count <= 262144) { "AI reply is too large. Nothing has been printed." }
                    response.write(buffer, 0, count)
                }
                response.toString(Charsets.UTF_8.name())
            }
        } finally {
            connection.disconnect()
        }
    }
}
