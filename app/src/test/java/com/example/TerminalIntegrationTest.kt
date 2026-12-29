package com.example

import androidx.compose.ui.graphics.Color
import com.example.terminal.AnsiParser
import com.example.terminal.RemoteTerminalConfig
import com.example.terminal.TerminalWebSocketClient
import com.example.terminal.TerminalWsEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TerminalIntegrationTest {

    @Test
    fun normalizeWsUrlConvertsHttpsAndBlocksInsecureRemoteWs() {
        assertEquals(
            "https://ubuntu-2604-1-x64-production.up.railway.app",
            RemoteTerminalConfig.DEFAULT_SERVER_URL
        )
        assertEquals(
            "wss://ubuntu-2604-1-x64-production.up.railway.app/ws/terminal",
            RemoteTerminalConfig.normalizeWsUrl(RemoteTerminalConfig.DEFAULT_SERVER_URL)
        )
        assertEquals(
            "wss://meu-terminal.up.railway.app/ws/terminal",
            RemoteTerminalConfig.normalizeWsUrl("https://meu-terminal.up.railway.app")
        )
        assertEquals(
            "wss://meu-terminal.up.railway.app/ws/terminal",
            RemoteTerminalConfig.normalizeWsUrl("wss://meu-terminal.up.railway.app/ws/terminal")
        )
        assertEquals(
            "ws://10.0.2.2:8080/ws/terminal",
            RemoteTerminalConfig.normalizeWsUrl("http://10.0.2.2:8080")
        )
        assertNull(RemoteTerminalConfig.normalizeWsUrl("ws://insecure-remote.example.com"))
        assertNull(RemoteTerminalConfig.normalizeWsUrl("http://insecure-remote.example.com"))
        assertNull(RemoteTerminalConfig.normalizeWsUrl("   "))
    }

    @Test
    fun normalizeHttpBaseUrlDerivesHealthEndpointHost() {
        assertEquals(
            "https://meu-terminal.up.railway.app",
            RemoteTerminalConfig.normalizeHttpBaseUrl("wss://meu-terminal.up.railway.app/ws/terminal")
        )
        assertEquals(
            "http://localhost:8080",
            RemoteTerminalConfig.normalizeHttpBaseUrl("ws://localhost:8080/ws/terminal")
        )
    }

    @Test
    fun parseServerMessageHandlesOutputStateErrorAndPong() {
        val output = TerminalWebSocketClient.parseServerMessage(
            """{"type":"output","sessionId":"abc","data":"hello\r\n"}"""
        )
        assertTrue(output is TerminalWsEvent.Output)
        assertEquals("abc", (output as TerminalWsEvent.Output).sessionId)
        assertEquals("hello\r\n", output.data)

        val state = TerminalWebSocketClient.parseServerMessage(
            """{"type":"session_state","sessionId":"abc","state":"ready","exitCode":0}"""
        )
        assertTrue(state is TerminalWsEvent.SessionStateChanged)
        assertEquals("ready", (state as TerminalWsEvent.SessionStateChanged).state)
        assertEquals(0, state.exitCode)

        val err = TerminalWebSocketClient.parseServerMessage(
            """{"type":"error","message":"Token inválido"}"""
        )
        assertTrue(err is TerminalWsEvent.ServerError)
        assertEquals("Token inválido", (err as TerminalWsEvent.ServerError).message)

        val pong = TerminalWebSocketClient.parseServerMessage("""{"type":"pong","ts":123}""")
        assertEquals(TerminalWsEvent.Pong, pong)

        assertNull(TerminalWebSocketClient.parseServerMessage("not-json"))
    }

    @Test
    fun ansiParserStripsClearScreenAndPreservesColors() {
        val input = "old text\u001B[2J\u001B[1;32mcoder@linux\u001B[0m:~\$ "
        val styled = AnsiParser.toAnnotatedString(input, Color.White)
        assertEquals("coder@linux:~\$ ", styled.text)
        assertNotNull(styled.spanStyles.firstOrNull { it.item.color == Color(0xFF89D185) })
    }

    @Test
    fun ansiParserHandlesCarriageReturnAndBackspace() {
        assertEquals("hello", AnsiParser.normalizeTerminalBuffer("helx\blo\rhello"))
    }
}
