package com.spoollabeler.ai

import java.net.URI
import java.net.URL
import java.security.MessageDigest

enum class AiService(val title: String) {
    LOCAL("LM Studio / local server"), CLAUDE("Claude / Anthropic"), OPENAI("OpenAI"), CUSTOM("Custom API"), OFF("Off / manual entry")
}

enum class AiApiFormat(val title: String, val route: String) {
    ANTHROPIC("Claude Messages", "/messages"), OPENAI_CHAT("OpenAI Chat Completions", "/chat/completions"), OPENAI_RESPONSES("OpenAI Responses", "/responses")
}

data class AiConfiguration(
    val service: AiService = AiService.LOCAL,
    val endpoint: String = "http://192.168.68.40:1234/v1/messages",
    val model: String = "google/gemma-4-26b-a4b",
    val format: AiApiFormat = AiApiFormat.ANTHROPIC,
    val anthropicVersion: String = "2023-06-01",
    val maxTokens: Int = 2048,
) {
    fun requestUrl(): URL {
        require(service != AiService.OFF) { "AI is off. Choose a service in AI settings or enter the label manually." }
        require(model.isNotBlank() && model.length <= 200 && model.none(Char::isISOControl)) { "Enter a vision-capable model ID." }
        require(maxTokens in 256..16384) { "Response token limit must be 256–16384." }
        if (format == AiApiFormat.ANTHROPIC) require(Regex("""[0-9]{4}-[0-9]{2}-[0-9]{2}""").matches(anthropicVersion)) { "Enter an API version date such as 2023-06-01." }
        val uri = URI(endpoint.trim().trimEnd('/'))
        require(uri.scheme in setOf("https", "http") && !uri.host.isNullOrBlank() && uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null) { "Enter an HTTP(S) API URL without embedded credentials, query or fragment." }
        require(uri.port == -1 || uri.port in 1..65535) { "API port must be 1–65535." }
        require(uri.scheme == "https" || isLocalHost(uri.host)) { "Use HTTPS for internet APIs. HTTP is allowed only for a numeric private-LAN address or localhost." }
        val base = uri.toASCIIString()
        val knownRoute = AiApiFormat.entries.firstOrNull { uri.path.endsWith(it.route) }
        require(knownRoute == null || knownRoute == format) { "The endpoint path does not match the chosen API format." }
        if (knownRoute != null) return URL(base)
        val versioned = if (uri.path.isNullOrEmpty()) "$base/v1" else base
        return URL(versioned + format.route)
    }

    fun credentialScope(): String {
        val url = requestUrl()
        val origin = "${service.name}|${url.protocol}://${url.host.lowercase(java.util.Locale.ROOT)}:${url.port.takeIf { it >= 0 } ?: url.defaultPort}"
        return MessageDigest.getInstance("SHA-256").digest(origin.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun validateKey(key: String?) {
        require(key == null || key.isEmpty() || key.none { it.isWhitespace() || it.isISOControl() }) { "API keys cannot contain whitespace." }
        require(key.isNullOrEmpty() || requestUrl().protocol == "https") { "API keys require HTTPS. Use HTTPS on the server before saving a key." }
    }

    companion object {
        /**
         * Current cloud models reason before answering, and those tokens count against the response limit, so the
         * cloud presets leave far more room than the local Gemma needs. Kept under the non-streaming sweet spot.
         */
        const val CLOUD_MAX_TOKENS = 16000

        fun defaults(service: AiService): AiConfiguration = when (service) {
            AiService.LOCAL -> AiConfiguration()
            AiService.CLAUDE -> AiConfiguration(service, "https://api.anthropic.com/v1/messages", "", AiApiFormat.ANTHROPIC, "2026-10-21", CLOUD_MAX_TOKENS)
            AiService.OPENAI -> AiConfiguration(service, "https://api.openai.com/v1/responses", "", AiApiFormat.OPENAI_RESPONSES, maxTokens = CLOUD_MAX_TOKENS)
            AiService.CUSTOM -> AiConfiguration(service, "", "", AiApiFormat.OPENAI_CHAT)
            AiService.OFF -> AiConfiguration(service)
        }

        private fun isLocalHost(host: String): Boolean {
            if (host == "localhost") return true
            val parts = host.split('.').map { it.toIntOrNull() ?: return false }
            if (parts.size != 4 || parts.any { it !in 0..255 }) return false
            return parts[0] == 10 || parts[0] == 127 || parts[0] == 192 && parts[1] == 168 || parts[0] == 172 && parts[1] in 16..31
        }
    }
}
