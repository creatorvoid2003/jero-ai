package com.jeroai.assistant.core

import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SupabaseAuthClientTest {
    @Test
    fun constructorRejectsUnsafeSupabaseEndpoints() {
        val context = RuntimeEnvironment.getApplication()
        listOf(
            "http://project.supabase.co",
            "https://user:pass@project.supabase.co",
            "https://project.supabase.co?redirect=elsewhere"
        ).forEach { url ->
            assertThrows(IllegalArgumentException::class.java) {
                SupabaseAuthClient(context, SupabaseAuthConfig(url, "public-key"))
            }
        }
    }
}
