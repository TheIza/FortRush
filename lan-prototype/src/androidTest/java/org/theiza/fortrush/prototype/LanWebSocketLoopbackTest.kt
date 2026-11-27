package org.TheIza.fortrush.prototype

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.net.Inet4Address
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class LanWebSocketLoopbackTest {
    @Test fun websocketCarriesMessagesBothWays() {
        val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val serverResult = CompletableFuture<String>()
        val server = Thread({
            try {
                listener.accept().use { socket ->
                    val connection = RawWebSocket.accept(socket)
                    val hello = RawWebSocket.readText(connection)
                    RawWebSocket.sendText(connection, "{\"type\":\"ack\"}", masked = false)
                    RawWebSocket.sendText(connection, "{\"type\":\"probe\"}", masked = false)
                    val pong = RawWebSocket.readText(connection)
                    serverResult.complete("$hello|$pong")
                }
            } catch (error: Throwable) {
                serverResult.completeExceptionally(error)
            } finally {
                listener.close()
            }
        }, "FortRush-WebSocket-loopback").apply { start() }

        val localAddress = InetAddress.getByName("127.0.0.1") as Inet4Address
        val client = RawWebSocket.connect(localAddress, listener.localPort)
        RawWebSocket.sendText(client, "{\"type\":\"hello\"}", masked = true)
        assertEquals("{\"type\":\"ack\"}", RawWebSocket.readText(client))
        assertEquals("{\"type\":\"probe\"}", RawWebSocket.readText(client))
        RawWebSocket.sendText(client, "{\"type\":\"pong\"}", masked = true)
        assertEquals("{\"type\":\"hello\"}|{\"type\":\"pong\"}", serverResult.get(5, TimeUnit.SECONDS))
        client.socket.close()
        server.join(5_000)
    }
}
