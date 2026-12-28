package com.jeroai.assistant.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ConnectionConfigTest {
    @Test
    fun supabaseConfigNormalizesValidHttpsUrl() {
        val result = SupabaseAuthConfig(
            " https://project.supabase.co/ ",
            " public-key "
        ).validated()

        assertEquals("https://project.supabase.co", result.projectUrl)
        assertEquals("public-key", result.anonKey)
    }

    @Test
    fun supabaseConfigRejectsInsecureOrAmbiguousUrls() {
        listOf(
            "http://project.supabase.co",
            "https://user:pass@project.supabase.co",
            "https://project.supabase.co?debug=true",
            "https://project.supabase.co#fragment",
            "not-a-url"
        ).forEach { url ->
            assertThrows(IllegalArgumentException::class.java) {
                SupabaseAuthConfig(url, "public-key").validated()
            }
        }
    }

    @Test
    fun gatewayConfigNormalizesValidHttpsUrl() {
        val result = NeuralGatewayConfig(" https://gateway.example.com/ ").validated()
        assertEquals("https://gateway.example.com", result.baseUrl)
    }

    @Test
    fun gatewayConfigRejectsInvalidUrlsAndBlankModels() {
        listOf(
            "http://gateway.example.com",
            "https://",
            "https://user:pass@gateway.example.com",
            "https://gateway.example.com?token=x",
            "https://gateway.example.com#fragment"
        ).forEach { url ->
            assertThrows(IllegalArgumentException::class.java) {
                NeuralGatewayConfig(url).validated()
            }
        }

        assertThrows(IllegalArgumentException::class.java) {
            NeuralGatewayConfig("https://gateway.example.com", chatModel = " ").validated()
        }
        assertThrows(IllegalArgumentException::class.java) {
            NeuralGatewayConfig("https://gateway.example.com", embeddingModel = " ").validated()
        }
    }
}
