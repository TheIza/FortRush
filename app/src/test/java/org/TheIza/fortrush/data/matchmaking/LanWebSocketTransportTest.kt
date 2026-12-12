package org.TheIza.fortrush.data.matchmaking

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets
import io.ktor.client.plugins.websocket.webSocket as clientWebSocket
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.cio.CIO as ServerCIO
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket as serverWebSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ServerSocket

class LanWebSocketTransportTest {
    @Test
    fun ktorClientAndServerExchangeBidirectionalFrames() = runBlocking {
        val port = ServerSocket(0).use { it.localPort }
        val server = embeddedServer(ServerCIO, host = "127.0.0.1", port = port) {
            install(WebSockets) { maxFrameSize = 4_096L }
            routing {
                serverWebSocket("/lan-test") {
                    val request = incoming.receive() as Frame.Text
                    send("ack:${request.readText()}")
                }
            }
        }
        val client = HttpClient(CIO) { install(ClientWebSockets) }
        try {
            server.start(wait = false)
            client.clientWebSocket(host = "127.0.0.1", port = port, path = "/lan-test") {
                send("reserve")
                val response = withTimeout(5_000) { incoming.receive() } as Frame.Text
                assertEquals("ack:reserve", response.readText())
            }
        } finally {
            client.close()
            server.stop(250, 1_000)
        }
    }
}
