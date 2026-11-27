package org.TheIza.fortrush.prototype

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

internal object RawWebSocket {
    private const val MAGIC = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
    data class Connection(val socket: Socket, val input: DataInputStream, val output: BufferedOutputStream)

    fun accept(socket: Socket): Connection {
        socket.soTimeout = 12_000
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val output = BufferedOutputStream(socket.getOutputStream())
        val request = readHeaders(input)
        require(request.startsWith("GET /game HTTP/1.1")) { "Ruta WebSocket incorrecta" }
        val key = request.lineSequence().firstOrNull { it.startsWith("Sec-WebSocket-Key:", true) }
            ?.substringAfter(":")?.trim() ?: error("Falta Sec-WebSocket-Key")
        val accept = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-1").digest((key + MAGIC).toByteArray(StandardCharsets.US_ASCII))
        )
        output.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n").toByteArray(StandardCharsets.US_ASCII))
        output.flush()
        return Connection(socket, input, output)
    }

    fun connect(address: Inet4Address, port: Int): Connection {
        val socket = Socket()
        socket.connect(InetSocketAddress(address, port), 5_000)
        socket.soTimeout = 12_000
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val output = BufferedOutputStream(socket.getOutputStream())
        val nonce = ByteArray(16).also(SecureRandom()::nextBytes)
        val key = Base64.getEncoder().encodeToString(nonce)
        output.write(("GET /game HTTP/1.1\r\nHost: ${address.hostAddress}:$port\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: $key\r\n\r\n").toByteArray(StandardCharsets.US_ASCII))
        output.flush()
        val response = readHeaders(input)
        require(response.startsWith("HTTP/1.1 101")) { "WebSocket rechazó el handshake: ${response.lineSequence().firstOrNull()}" }
        val expected = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + MAGIC).toByteArray(StandardCharsets.US_ASCII)))
        val actual = response.lineSequence().firstOrNull { it.startsWith("Sec-WebSocket-Accept:", true) }?.substringAfter(":")?.trim()
        require(actual == expected) { "Respuesta de handshake no válida" }
        return Connection(socket, input, output)
    }

    fun sendText(connection: Connection, text: String, masked: Boolean) {
        val payload = text.toByteArray(StandardCharsets.UTF_8)
        require(payload.size < 65_536) { "Mensaje de prueba demasiado grande" }
        val mask = if (masked) ByteArray(4).also(SecureRandom()::nextBytes) else byteArrayOf()
        connection.output.write(0x81)
        val maskBit = if (masked) 0x80 else 0
        when {
            payload.size < 126 -> connection.output.write(maskBit or payload.size)
            else -> {
                connection.output.write(maskBit or 126)
                connection.output.write(payload.size ushr 8)
                connection.output.write(payload.size and 0xff)
            }
        }
        if (masked) connection.output.write(mask)
        val encoded = if (masked) ByteArray(payload.size) { i -> (payload[i].toInt() xor mask[i % 4].toInt()).toByte() } else payload
        connection.output.write(encoded)
        connection.output.flush()
    }

    fun readText(connection: Connection): String {
        val first = connection.input.readUnsignedByte()
        val second = connection.input.readUnsignedByte()
        val opcode = first and 0x0f
        require(first and 0x80 != 0) { "No se admiten fragmentos en esta prueba" }
        require(opcode == 1) { "Frame recibido no es texto (opcode=$opcode)" }
        val masked = second and 0x80 != 0
        var length = (second and 0x7f).toLong()
        if (length == 126L) length = connection.input.readUnsignedShort().toLong()
        if (length == 127L) length = connection.input.readLong()
        require(length in 0..65_535) { "Frame fuera del límite del prototipo" }
        val mask = if (masked) ByteArray(4).also(connection.input::readFully) else byteArrayOf()
        val bytes = ByteArray(length.toInt()).also(connection.input::readFully)
        if (masked) for (i in bytes.indices) bytes[i] = (bytes[i].toInt() xor mask[i % 4].toInt()).toByte()
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun readHeaders(input: DataInputStream): String {
        val bytes = ByteArrayOutputStream()
        var matched = 0
        while (bytes.size() < 8_192) {
            val byte = input.read()
            if (byte < 0) error("La conexión se cerró durante el handshake")
            bytes.write(byte)
            matched = when {
                matched == 0 && byte == 13 -> 1
                matched == 1 && byte == 10 -> 2
                matched == 2 && byte == 13 -> 3
                matched == 3 && byte == 10 -> 4
                byte == 13 -> 1
                else -> 0
            }
            if (matched == 4) return bytes.toString(StandardCharsets.US_ASCII)
        }
        error("Handshake excede el límite")
    }
}

internal class LanHost(private val nsd: NsdManager, private val onStatus: (String) -> Unit) {
    private val stopped = AtomicBoolean(false)
    private var server: ServerSocket? = null
    private var peer: Socket? = null
    private var registration: NsdManager.RegistrationListener? = null

    fun start() {
        Thread({
            try {
                val listener = ServerSocket(0)
                server = listener
                val info = NsdServiceInfo().apply {
                    serviceName = "FortRush-Kotlin-${UUID.randomUUID().toString().take(6)}"
                    serviceType = SERVICE_TYPE
                    port = listener.localPort
                }
                val reg = object : NsdManager.RegistrationListener {
                    override fun onServiceRegistered(serviceInfo: NsdServiceInfo) { onStatus("Anfitrión visible: ${serviceInfo.serviceName}") }
                    override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) { onStatus("NSD no pudo anunciar: código $errorCode") }
                    override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
                    override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) { onStatus("NSD no pudo retirarse: código $errorCode") }
                }
                registration = reg
                nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, reg)
                onStatus("Esperando al segundo dispositivo en la misma red…")
                val socket = listener.accept()
                peer = socket
                onStatus("Dispositivo conectado. Comprobando WebSocket…")
                val connection = RawWebSocket.accept(socket)
                val hello = RawWebSocket.readText(connection)
                require(hello.contains("\"type\":\"hello\"")) { "Mensaje inicial inesperado" }
                RawWebSocket.sendText(connection, "{\"type\":\"host_ack\"}", masked = false)
                RawWebSocket.sendText(connection, "{\"type\":\"host_probe\"}", masked = false)
                val pong = RawWebSocket.readText(connection)
                require(pong.contains("\"type\":\"client_pong\"")) { "No llegó la respuesta bidireccional" }
                onStatus("PRUEBA COMPLETA: NSD + WebSocket bidireccional")
                connection.socket.close()
            } catch (error: Exception) {
                if (!stopped.get()) onStatus("Error del anfitrión: ${error.message ?: error.javaClass.simpleName}")
            }
        }, "FortRush-LAN-host").start()
    }

    fun stop() {
        stopped.set(true)
        runCatching { peer?.close() }
        runCatching { server?.close() }
        registration?.let { runCatching { nsd.unregisterService(it) } }
    }

    companion object { const val SERVICE_TYPE = "_fortrush._tcp." }
}

internal class LanClient(private val nsd: NsdManager, private val onStatus: (String) -> Unit) {
    private val stopped = AtomicBoolean(false)
    private var discovery: NsdManager.DiscoveryListener? = null

    fun findAndConnect() {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) { onStatus("Buscando anfitrión en la red local…") }
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType.trimEnd('.') != LanHost.SERVICE_TYPE.trimEnd('.')) return
                onStatus("Anfitrión encontrado. Resolviendo dirección…")
                nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                        if (!stopped.get()) onStatus("No se pudo resolver NSD: código $errorCode")
                    }
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        Thread({
                            try {
                                val address = info.host as? Inet4Address ?: error("NSD no devolvió una dirección IPv4")
                                val connection = RawWebSocket.connect(address, info.port)
                                RawWebSocket.sendText(connection, "{\"type\":\"hello\"}", masked = true)
                                require(RawWebSocket.readText(connection).contains("\"type\":\"host_ack\"")) { "No llegó la confirmación del anfitrión" }
                                require(RawWebSocket.readText(connection).contains("\"type\":\"host_probe\"")) { "No llegó el mensaje del anfitrión" }
                                RawWebSocket.sendText(connection, "{\"type\":\"client_pong\"}", masked = true)
                                onStatus("PRUEBA COMPLETA: NSD + WebSocket bidireccional")
                                connection.socket.close()
                                stop()
                            } catch (error: Exception) {
                                if (!stopped.get()) onStatus("Error del cliente: ${error.message ?: error.javaClass.simpleName}")
                            }
                        }, "FortRush-LAN-client").start()
                    }
                })
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                onStatus("No se pudo iniciar NSD: código $errorCode")
                runCatching { nsd.stopServiceDiscovery(this) }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsd.stopServiceDiscovery(this) }
            }
        }
        discovery = listener
        nsd.discoverServices(LanHost.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    fun stop() {
        stopped.set(true)
        discovery?.let { runCatching { nsd.stopServiceDiscovery(it) } }
    }
}
