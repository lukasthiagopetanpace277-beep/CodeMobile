package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.auth.AuthApiClient
import com.example.auth.AuthSessionStore
import com.example.auth.UserRole
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AuthIntegrationTest {

    @Test
    fun parseBootstrapStatusReadsFlagsCorrectly() {
        val status = AuthApiClient.parseBootstrapStatus(
            JSONObject("""{"needsSetup":true,"registrationEnabled":false}""")
        )
        assertTrue(status.needsSetup)
        assertFalse(status.registrationEnabled)
    }

    @Test
    fun parseAuthSessionAndLinuxIdentityFields() {
        val json = JSONObject(
            """
            {
              "token": "tok_abc123",
              "sessionId": "sess_1",
              "expiresAt": 1999999999000,
              "user": {
                "id": "u-42",
                "username": "maria_dev",
                "email": "maria@exemplo.com",
                "displayName": "Maria Silva",
                "role": "admin",
                "linuxUsername": "cm_maria_dev",
                "homeDir": "/data/workspaces/homes/cm_maria_dev",
                "shell": "/bin/zsh",
                "uid": 1005,
                "gid": 1005,
                "osProvisioned": true,
                "disabled": false,
                "activeTerminals": 2,
                "activeLoginSessions": 1
              }
            }
            """.trimIndent()
        )
        val session = AuthApiClient.parseAuthSession(json)
        assertEquals("tok_abc123", session.token)
        assertEquals("sess_1", session.sessionId)
        assertEquals(UserRole.ADMIN, session.user.role)
        assertEquals("cm_maria_dev", session.user.linuxUsername)
        assertEquals("/data/workspaces/homes/cm_maria_dev", session.user.homeDir)
        assertEquals(1005, session.user.uid)
        assertEquals(1005, session.user.gid)
        assertTrue(session.user.osProvisioned)
        assertEquals("MS", session.user.initials)
        assertEquals("Zsh", session.user.shellLabel)
        assertEquals(2, session.user.activeTerminals)
        assertEquals(1, session.user.activeLoginSessions)
    }

    @Test
    fun authSessionStoreHonorsRememberMeAndClearsTokenOnLogout() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AuthSessionStore(context)

        // With rememberMe = true, token persists
        store.saveSession(
            serverUrl = "https://terminal.up.railway.app",
            username = "joao",
            token = "secret_token_1",
            expiresAt = 9999999999L,
            rememberMe = true
        )
        val persisted = store.load()
        assertEquals("https://terminal.up.railway.app", persisted.serverUrl)
        assertEquals("joao", persisted.lastUsername)
        assertEquals("secret_token_1", persisted.sessionToken)

        // With rememberMe = false, token is NOT persisted to disk
        store.saveSession(
            serverUrl = "https://terminal.up.railway.app",
            username = "joao",
            token = "secret_token_2",
            expiresAt = 9999999999L,
            rememberMe = false
        )
        val ephemeral = store.load()
        assertNull(ephemeral.sessionToken)
        assertEquals("joao", ephemeral.lastUsername)

        // Re-save and verify clearSession wipes token
        store.saveSession("https://terminal.up.railway.app", "joao", "secret_token_3", 9999999999L, true)
        store.clearSession()
        assertNull(store.load().sessionToken)
    }

    @Test
    fun parseRailway502ErrorReadsMessageFieldAndExplainsCause() {
        val raw = """{"status":"error","code":502,"message":"Application failed to respond","request_id":"req-1"}"""
        val detail = AuthApiClient.parseErrorBody(raw, "fallback")
        assertEquals("Application failed to respond", detail)

        val formatted = AuthApiClient.formatStatusError(502, detail)
        assertTrue(formatted.contains("HTTP 502"))
        assertTrue(formatted.contains("Application failed to respond"))
        assertTrue(formatted.contains("terminal-backend"))
    }
}
