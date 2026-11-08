package com.spoollabeler.ai

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AiWireFormatsTest {
    private val chat = AiConfiguration(service = AiService.CUSTOM, endpoint = "https://example.com/v1/chat/completions", model = "vision", format = AiApiFormat.OPENAI_CHAT)
    private val responses = chat.copy(endpoint = "https://example.com/v1/responses", format = AiApiFormat.OPENAI_RESPONSES)
    private val label = JSONObject().put("color_name", "Purple").put("material", "PLA").put("brand", JSONObject.NULL).put("product", JSONObject.NULL)
        .put("color_uses", JSONArray(listOf("Purple grapes", "Eggplant skin"))).put("label_text", "PLA Purple").toString()

    @Test fun openAiChatUsesImageUrlAndBearerKey() {
        val request = LabelPhotoProtocol.request(chat, "bytes")
        val content = request.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("data:image/jpeg;base64,bytes", content.getJSONObject(1).getJSONObject("image_url").getString("url"))
        assertEquals(2048, request.getInt("max_completion_tokens"))
        assertFalse(request.has("temperature"))
        val headers = LabelPhotoProtocol.headers(chat, "dummy-key")
        assertEquals("Bearer dummy-key", headers["Authorization"])
        assertFalse(headers.containsKey("x-api-key"))
    }

    @Test fun responsesUsesInputImageAndDisablesResponseStorage() {
        val request = LabelPhotoProtocol.request(responses, "bytes")
        val content = request.getJSONArray("input").getJSONObject(0).getJSONArray("content")
        assertEquals("input_text", content.getJSONObject(0).getString("type"))
        assertEquals("input_image", content.getJSONObject(1).getString("type"))
        assertEquals("data:image/jpeg;base64,bytes", content.getJSONObject(1).getString("image_url"))
        assertFalse(request.getBoolean("store"))
    }

    @Test fun claudeUsesVersionAndApiKeyHeaders() {
        val config = AiConfiguration(endpoint = "https://example.com/v1/messages")
        val headers = LabelPhotoProtocol.headers(config, "dummy-key")
        assertEquals("dummy-key", headers["x-api-key"])
        assertEquals("2023-06-01", headers["anthropic-version"])
        assertFalse(headers.containsKey("Authorization"))
    }

    @Test fun connectionTestsNeverContainAnImage() {
        for (format in AiApiFormat.entries) {
            val config = chat.copy(format = format)
            val request = LabelPhotoProtocol.request(config)
            assertFalse(request.toString().contains("base64"))
            assertFalse(request.toString().contains("image_url"))
            assertTrue(request.toString().contains("text-only connection test"))
        }
    }

    @Test fun parsesChatAndResponsesAndRejectsIncompleteReplies() {
        val chatReply = JSONObject().put("model", "vision-2026-11-07").put("choices", JSONArray().put(JSONObject().put("finish_reason", "stop")
            .put("message", JSONObject().put("content", label))))
        assertEquals("Purple", LabelPhotoProtocol.response(chatReply.toString(), chat).colorName)
        chatReply.getJSONArray("choices").getJSONObject(0).put("finish_reason", "length")
        assertTrue(runCatching { LabelPhotoProtocol.response(chatReply.toString(), chat) }.exceptionOrNull()!!.message!!.contains("token limit"))
        chatReply.getJSONArray("choices").getJSONObject(0).put("finish_reason", "content_filter")
        assertTrue(runCatching { LabelPhotoProtocol.response(chatReply.toString(), chat) }.exceptionOrNull()!!.message!!.contains("declined"))
        val responseReply = JSONObject().put("model", "vision").put("status", "completed").put("output", JSONArray()
            .put(JSONObject().put("type", "reasoning"))
            .put(JSONObject().put("type", "message").put("content", JSONArray().put(JSONObject().put("type", "output_text").put("text", label)))))
        assertEquals("PLA", LabelPhotoProtocol.response(responseReply.toString(), responses).material)
        assertTrue(runCatching { LabelPhotoProtocol.response(responseReply.put("status", "incomplete").toString(), responses) }.isFailure)
    }

    @Test fun genericUsesAreReplacedWithConcreteShadeExamples() {
        assertEquals(listOf("Purple grapes", "Eggplant skin"), ColorUseSuggestions.improve("Purple", listOf("Flowers", "Fairytale props")))
        assertEquals(listOf("Lavender blooms", "Lilac petals"), ColorUseSuggestions.improve("Lavender Purple", listOf("Flowers", "Decor")))
        assertEquals(listOf("Army men", "Military vehicles"), ColorUseSuggestions.improve("Olive Green", listOf("Nature", "Crafts")))
        assertEquals(listOf("Amethyst", "Purple grapes"), ColorUseSuggestions.improve("Purple", listOf("Amethyst", "Purple grapes")))
        assertTrue(ColorUseSuggestions.improve("Unrecognized shade", listOf("Flowers", "Crafts")).isEmpty())
    }
}
