package com.spoollabeler.ai

import org.junit.Assert.*
import org.junit.Test

class AiConfigurationTest {
    @Test fun normalizesBaseUrlsAndKeepsExplicitEndpoints() {
        val chat = AiConfiguration(service = AiService.CUSTOM, endpoint = "https://example.com/v1/", model = "vision-model", format = AiApiFormat.OPENAI_CHAT)
        assertEquals("https://example.com/v1/chat/completions", chat.requestUrl().toString())
        assertEquals("https://example.com/v1/chat/completions", chat.copy(endpoint = "https://example.com").requestUrl().toString())
        assertEquals(chat.requestUrl(), chat.copy(endpoint = chat.requestUrl().toString()).requestUrl())
        assertEquals("http://192.168.5.20:1234/v1/messages", AiConfiguration(endpoint = "http://192.168.5.20:1234/v1").requestUrl().toString())
    }

    @Test fun refusesPublicHttpCredentialsInUrlsAndFormatMismatch() {
        val urls = listOf("http://example.com/v1/messages", "https://user:password@example.com/v1/messages", "https://example.com/v1/messages?key=secret", "https://example.com/v1/messages#fragment", "file:///tmp/test", "https://example.com/v1/responses")
        urls.forEach { endpoint -> assertTrue(endpoint, runCatching { AiConfiguration(endpoint = endpoint).requestUrl() }.isFailure) }
        assertTrue(runCatching { AiConfiguration(endpoint = "http://169.254.169.254/v1/messages").requestUrl() }.isFailure)
    }

    @Test fun credentialsAreBoundToServiceAndHostNotModel() {
        val config = AiConfiguration(endpoint = "https://example.com/v1/messages")
        assertEquals(config.credentialScope(), config.copy(model = "other-vision-model").credentialScope())
        assertNotEquals(config.credentialScope(), config.copy(endpoint = "https://other.example.com/v1/messages").credentialScope())
        assertNotEquals(config.credentialScope(), config.copy(service = AiService.CUSTOM).credentialScope())
        assertTrue(runCatching { AiConfiguration().validateKey("dummy-test-key") }.isFailure)
        assertTrue(runCatching { config.validateKey("a\nb") }.isFailure)
        config.validateKey("dummy-test-key")
    }

    @Test fun offAndMissingModelCannotSendRequests() {
        assertTrue(runCatching { AiConfiguration.defaults(AiService.OFF).requestUrl() }.isFailure)
        assertTrue(runCatching { AiConfiguration.defaults(AiService.OPENAI).requestUrl() }.isFailure)
        assertTrue(runCatching { AiConfiguration(maxTokens = 0).requestUrl() }.isFailure)
    }
}
