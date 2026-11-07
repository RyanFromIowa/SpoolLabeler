package com.spoollabeler.ai

import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LabelPhotoClientTest {
    private fun withServer(status: Int, body: String, action: (LabelPhotoClient) -> Unit) {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val worker = Executors.newSingleThreadExecutor()
        val received = worker.submit<String> {
            server.accept().use { socket ->
                socket.soTimeout = 5000
                val input = socket.getInputStream()
                val header = StringBuilder()
                while (!header.endsWith("\r\n\r\n")) {
                    val next = input.read()
                    check(next >= 0 && header.length < 16384)
                    header.append(next.toChar())
                }
                assertTrue(header.startsWith("POST /v1/messages HTTP/1.1"))
                val length = Regex("""(?im)^Content-Length: (\d+)""").find(header)!!.groupValues[1].toInt()
                val request = input.readNBytes(length).toString(Charsets.UTF_8)
                val response = body.toByteArray(Charsets.UTF_8)
                socket.getOutputStream().write(("HTTP/1.1 $status Test\r\nContent-Length: "+response.size+"\r\nLocation: http://127.0.0.1:1/never\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
                socket.getOutputStream().write(response)
                request
            }
        }
        try {
            action(LabelPhotoClient(URL("http://127.0.0.1:"+server.localPort+"/v1/messages")))
            val request = JSONObject(received.get(5, TimeUnit.SECONDS))
            assertEquals("image/jpeg", request.getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(1).getJSONObject("source").getString("media_type"))
        } finally {
            server.close()
            worker.shutdownNow()
        }
    }

    @Test fun sendsOnePhotoAndReadsValidReply() {
        val result = JSONObject().put("color_name", "Red").put("material", "PETG")
            .put("brand", JSONObject.NULL).put("product", JSONObject.NULL)
            .put("color_uses", JSONArray(listOf("Blood", "Fire engines"))).put("label_text", "PETG Red")
        val body = JSONObject().put("model", LabelPhotoProtocol.MODEL).put("stop_reason", "end_turn")
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", result.toString()))).toString()
        withServer(200, body) { client -> assertEquals("Red", client.read("image-bytes").colorName) }
    }

    @Test fun redirectFailsInsteadOfSendingPhotoToAnotherHost() {
        withServer(302, "") { client ->
            val failure = runCatching { client.read("image-bytes") }.exceptionOrNull()
            assertNotNull(failure)
            assertTrue(failure!!.message!!.contains("HTTP 302"))
        }
    }

    @Test fun oversizeReplyIsRejected() {
        withServer(200, "x".repeat(262145)) { client ->
            assertTrue(runCatching { client.read("image-bytes") }.exceptionOrNull()!!.message!!.contains("too large"))
        }
    }
}
