package com.mc0xy.qianjibridge

import com.mc0xy.qianjibridge.ai.AiClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 视觉请求构建验证：证明发给服务商的请求体里一定包含图片数据，
 * 排除「App 没把图传给 AI」的可能性。
 */
class VisionPayloadTest {

    private fun userContent(payload: JsonObject): JsonArray {
        val messages = payload["messages"] as JsonArray
        assertEquals(2, messages.size)
        assertEquals("system", ((messages[0] as JsonObject)["role"] as JsonPrimitive).content)
        val user = messages[1] as JsonObject
        assertEquals("user", (user["role"] as JsonPrimitive).content)
        return user["content"] as JsonArray
    }

    @Test
    fun `payload contains image_url data part`() {
        val fakeBase64 = "/9j/4AAQSkZJRgABAQ" + "A".repeat(4000) // 模拟真实 JPEG base64 片段
        val payload = AiClient.buildVisionPayload("glm-4.5v", fakeBase64, null, null)

        val content = userContent(payload)
        assertEquals(2, content.size)

        val textPart = content[0] as JsonObject
        assertEquals("text", (textPart["type"] as JsonPrimitive).content)

        val imagePart = content[1] as JsonObject
        assertEquals("image_url", (imagePart["type"] as JsonPrimitive).content)
        val url = (((imagePart["image_url"] as JsonObject)["url"]) as JsonPrimitive).content
        assertTrue("URL 必须以 data:image/jpeg;base64, 开头", url.startsWith("data:image/jpeg;base64,"))
        assertTrue("base64 图片数据必须完整包含在请求中", url.length > 4000)
        assertTrue(url.endsWith(fakeBase64))
    }

    @Test
    fun `temperature and reasoning_effort are mutually exclusive`() {
        val b64 = "dGVzdA=="
        val plain = AiClient.buildVisionPayload("m", b64, null, null)
        assertNotNull((plain["temperature"] as JsonPrimitive))
        assertFalse(plain.containsKey("reasoning_effort"))

        val reasoning = AiClient.buildVisionPayload("m", b64, null, "low")
        assertFalse(reasoning.containsKey("temperature"))
        assertEquals("low", (reasoning["reasoning_effort"] as JsonPrimitive).content)
    }

    @Test
    fun `system prompt is passed through`() {
        val payload = AiClient.buildVisionPayload("m", "dGVzdA==", "自定义提示词", null)
        val messages = payload["messages"] as JsonArray
        val systemContent = ((messages[0] as JsonObject)["content"] as JsonPrimitive).content
        assertEquals("自定义提示词", systemContent)
    }

    @Test
    fun `payload uses provided image mime`() {
        val payload = AiClient.buildVisionPayload("m", "AAA", null, null, imageMime = "image/png")
        val content = userContent(payload)
        val imagePart = content[1] as JsonObject
        val url = ((imagePart["image_url"] as JsonObject)["url"] as JsonPrimitive).content
        assertEquals("data:image/png;base64,AAA", url)
    }
}
