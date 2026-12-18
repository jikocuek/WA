package id.agy.terminal

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Proxy HTTP CONNECT lokal (127.0.0.1). Engine glibc tidak punya /etc/resolv.conf di Android,
 * jadi seluruh lalu lintas HTTPS dilewatkan ke sini via HTTPS_PROXY dan DNS di-resolve oleh
 * resolver Android milik proses aplikasi.
 */
class LocalProxy {
    private val server = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
    val port: Int get() = server.localPort

    fun start() {
        thread(isDaemon = true, name = "agy-proxy") {
            while (!server.isClosed) {
                val client = try { server.accept() } catch (e: IOException) { break }
                thread(isDaemon = true) { handle(client) }
            }
        }
    }

    private fun readHeader(input: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < 16_384) {
            val b = input.read()
            if (b < 0) return null
            sb.append(b.toChar())
            if (sb.endsWith("\r\n\r\n")) return sb.toString()
        }
        return null
    }

    private fun handle(client: Socket) {
        var upstream: Socket? = null
        try {
            client.soTimeout = 30_000
            val cin = client.getInputStream()
            val cout = client.getOutputStream()
            val header = readHeader(cin) ?: return
            val first = header.substringBefore("\r\n").split(" ")
            if (first.size < 2 || !first[0].equals("CONNECT", true)) {
                cout.write("HTTP/1.1 501 Not Implemented\r\nConnection: close\r\n\r\n".toByteArray())
                return
            }
            val target = first[1]
            val host = target.substringBeforeLast(":").trim('[', ']')
            val port = target.substringAfterLast(":").toIntOrNull() ?: 443
            upstream = Socket().apply { connect(InetSocketAddress(host, port), 15_000) }
            client.soTimeout = 0
            cout.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
            cout.flush()
            val up = upstream
            val t = thread(isDaemon = true) { pipe(up.getInputStream(), cout, client, up) }
            pipe(cin, up.getOutputStream(), client, up)
            t.join(2000)
        } catch (e: Exception) {
            try {
                client.getOutputStream().write("HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\n\r\n".toByteArray())
            } catch (_: Exception) {}
        } finally {
            try { upstream?.close() } catch (_: Exception) {}
            try { client.close() } catch (_: Exception) {}
        }
    }

    private fun pipe(i: InputStream, o: OutputStream, a: Socket, b: Socket) {
        val buf = ByteArray(16 * 1024)
        try {
            while (true) {
                val n = i.read(buf)
                if (n < 0) break
                o.write(buf, 0, n)
                o.flush()
            }
        } catch (_: Exception) {
        } finally {
            try { a.close() } catch (_: Exception) {}
            try { b.close() } catch (_: Exception) {}
        }
    }
}
