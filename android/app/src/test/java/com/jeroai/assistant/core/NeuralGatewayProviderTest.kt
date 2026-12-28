package com.jeroai.assistant.core

import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NeuralGatewayProviderTest {
    @Test
    fun chatAndEmbeddingRequestsFailClosedWithoutSessionToken() {
        val provider = NeuralGatewayProvider(
            NeuralGatewayConfig("https://gateway.example.com"),
            accessTokenProvider = { null }
        )

        val chatError = assertThrows(IllegalStateException::class.java) {
            provider.generate("Hello", emptyList())
        }
        assertTrue(chatError.message.orEmpty().contains("Sign in"))

        val embeddingError = assertThrows(IllegalStateException::class.java) {
            provider.embed("sample text")
        }
        assertTrue(embeddingError.message.orEmpty().contains("Sign in"))
    }

    @Test
    fun blankPromptsDoNotMakeGatewayRequests() {
        val provider = NeuralGatewayProvider(
            NeuralGatewayConfig("https://gateway.example.com"),
            accessTokenProvider = { null }
        )

        org.junit.Assert.assertNull(provider.generate(" ", emptyList()))
        org.junit.Assert.assertNull(provider.embed(" "))
    }
}
