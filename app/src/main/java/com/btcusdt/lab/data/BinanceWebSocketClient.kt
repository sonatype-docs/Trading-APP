package com.btcusdt.lab.data

import com.btcusdt.lab.model.Candle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.security.SecureRandom
import java.util.Base64
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.math.max
import kotlin.math.min

data class LiveKlineTick(
    val symbol: String,
    val openTimeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val isClosed: Boolean,
    val eventTimeMs: Long
)

/**
 * Pure-Kotlin RFC-6455 TLS WebSocket client for Binance real-time 1m kline stream
 * (wss://stream.binance.com:9443/ws/btcusdt@kline_1m) with auto-reconnect.
 */
class BinanceWebSocketClient(
    private val scope: CoroutineScope,
    private val onTick: (LiveKlineTick) -> Unit,
    private val onStateChange: (Boolean, String) -> Unit
) {
    private var job: Job? = null
    @Volatile private var activeSocket: Socket? = null

    fun start(symbol: String = "BTCUSDT") {
        stop()
        val stream = "${symbol.lowercase()}@kline_1m"
        job = scope.launch(Dispatchers.IO) {
            var backoffMs = 1500L
            while (isActive) {
                try {
                    onStateChange(false, "WS connecting…")
                    connectOnce(symbol, stream)
                    backoffMs = 1500L
                } catch (e: Exception) {
                    if (!isActive) break
                    onStateChange(false, "WS reconnecting…")
                    delay(backoffMs)
                    backoffMs = min(20_000L, backoffMs * 2)
                } finally {
                    closeQuietly()
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        closeQuietly()
    }

    private fun closeQuietly() {
        try {
            activeSocket?.close()
        } catch (_: Exception) {
        }
        activeSocket = null
    }

    private fun connectOnce(symbol: String, stream: String) {
        val host = "stream.binance.com"
        val port = 9443
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val sock = factory.createSocket(host, port) as SSLSocket
        sock.soTimeout = 30_000
        sock.startHandshake()
        activeSocket = sock

        val keyBytes = ByteArray(16)
        SecureRandom().nextBytes(keyBytes)
        val wsKey = Base64.getEncoder().encodeToString(keyBytes)

        val out = sock.getOutputStream()
        val handshake = buildString {
            append("GET /ws/$stream HTTP/1.1\r\n")
            append("Host: $host:$port\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Key: $wsKey\r\n")
            append("Sec-WebSocket-Version: 13\r\n\r\n")
        }
        out.write(handshake.toByteArray(Charsets.US_ASCII))
        out.flush()

        val input = BufferedInputStream(sock.getInputStream(), 16384)
        val statusLine = readHttpLine(input)
        if (!statusLine.contains("101")) {
            throw IllegalStateException("WebSocket handshake failed: $statusLine")
        }
        while (true) {
            val line = readHttpLine(input)
            if (line.isEmpty()) break
        }
        onStateChange(true, "WS Live 1s")

        val dataIn = DataInputStream(input)
        val fragBuffer = ByteArrayOutputStream()
        var fragOpcode = -1

        while (job?.isActive == true && !sock.isClosed) {
            val b0 = dataIn.read()
            if (b0 == -1) break
            val b1 = dataIn.read()
            if (b1 == -1) break

            val fin = (b0 and 0x80) != 0
            val opcode = b0 and 0x0F
            val masked = (b1 and 0x80) != 0
            var len = (b1 and 0x7F).toLong()
            if (len == 126L) {
                len = dataIn.readUnsignedShort().toLong()
            } else if (len == 127L) {
                len = dataIn.readLong()
            }
            val maskKey = if (masked) ByteArray(4).also { dataIn.readFully(it) } else null
            if (len < 0 || len > 4_000_000) break

            val payload = ByteArray(len.toInt())
            dataIn.readFully(payload)
            if (maskKey != null) {
                for (i in payload.indices) {
                    payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
                }
            }

            when (opcode) {
                0x8 -> { // Close
                    break
                }
                0x9 -> { // Ping -> Pong
                    sendControlFrame(out, 0xA, payload)
                }
                0xA -> { // Pong
                }
                0x1, 0x2, 0x0 -> {
                    if (opcode != 0x0) {
                        fragBuffer.reset()
                        fragOpcode = opcode
                    }
                    fragBuffer.write(payload)
                    if (fin && (fragOpcode == 0x1 || fragOpcode == 0x2)) {
                        val text = fragBuffer.toString(Charsets.UTF_8.name())
                        fragBuffer.reset()
                        parseKlineMessage(symbol, text)?.let(onTick)
                    }
                }
            }
        }
    }

    private fun sendControlFrame(out: OutputStream, opcode: Int, payload: ByteArray) {
        val mask = ByteArray(4)
        SecureRandom().nextBytes(mask)
        val header = ByteArray(2 + 4)
        header[0] = (0x80 or opcode).toByte()
        header[1] = (0x80 or (payload.size and 0x7F)).toByte()
        System.arraycopy(mask, 0, header, 2, 4)
        val masked = ByteArray(payload.size) { i ->
            (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
        }
        synchronized(out) {
            out.write(header)
            out.write(masked)
            out.flush()
        }
    }

    private fun readHttpLine(input: InputStream): String {
        val sb = StringBuilder()
        var prev = -1
        while (true) {
            val c = input.read()
            if (c == -1) break
            if (c == '\n'.code) {
                if (prev == '\r'.code && sb.isNotEmpty()) {
                    sb.setLength(sb.length - 1)
                }
                break
            }
            sb.append(c.toChar())
            prev = c
        }
        return sb.toString()
    }

    private fun parseKlineMessage(symbol: String, json: String): LiveKlineTick? {
        return runCatching {
            val obj = JSONObject(json)
            val k = obj.optJSONObject("k") ?: return null
            LiveKlineTick(
                symbol = symbol,
                openTimeMs = k.getLong("t"),
                open = k.getString("o").toDouble(),
                high = k.getString("h").toDouble(),
                low = k.getString("l").toDouble(),
                close = k.getString("c").toDouble(),
                volume = k.getString("v").toDouble(),
                isClosed = k.optBoolean("x", false),
                eventTimeMs = obj.optLong("E", System.currentTimeMillis())
            )
        }.getOrNull()
    }

    companion object {
        fun mergeLiveTickIntoCandles(
            candles: List<Candle>,
            tick: LiveKlineTick,
            tfMinutes: Int
        ): List<Candle> {
            if (candles.isEmpty()) return candles
            val stepMs = max(1, tfMinutes) * 60_000L
            val bucketOpen = (tick.openTimeMs / stepMs) * stepMs
            val last = candles.last()
            return if (last.openTimeMs == bucketOpen) {
                val updated = last.copy(
                    high = max(last.high, tick.high),
                    low = min(last.low, tick.low),
                    close = tick.close,
                    volume = if (tfMinutes == 1) tick.volume else last.volume + (tick.volume * 0.01),
                    isPartial = !tick.isClosed || tfMinutes > 1
                )
                candles.dropLast(1) + updated
            } else if (bucketOpen > last.openTimeMs) {
                candles + Candle(
                    openTimeMs = bucketOpen,
                    open = tick.open,
                    high = tick.high,
                    low = tick.low,
                    close = tick.close,
                    volume = tick.volume,
                    minutesCovered = 1,
                    isPartial = !tick.isClosed || tfMinutes > 1
                )
            } else {
                candles
            }
        }
    }
}
