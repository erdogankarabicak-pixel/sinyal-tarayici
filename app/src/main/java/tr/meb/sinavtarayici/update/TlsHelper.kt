package tr.meb.sinavtarayici.update

import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Android 4.4'te GitHub HTTPS için TLS 1.2 zorunlu.
 */
object TlsHelper {
    fun open(url: String): HttpURLConnection {
        enableTls12OnKitKat()
        val connection = URL(url).openConnection() as HttpURLConnection
        if (connection is HttpsURLConnection && Build.VERSION.SDK_INT in 16..20) {
            connection.sslSocketFactory = Tls12SocketFactory(connection.sslSocketFactory)
        }
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 20_000
        connection.readTimeout = 120_000
        connection.setRequestProperty("User-Agent", "SinyalTarayici/1.0 (Android)")
        connection.setRequestProperty("Accept", "*/*")
        return connection
    }

    /**
     * Bazı KitKat cihazlarda redirect zinciri (github → objects.githubusercontent) kopuyor.
     */
    fun openFollowingRedirects(url: String, maxRedirects: Int = 8): HttpURLConnection {
        var current = url
        repeat(maxRedirects) {
            val connection = open(current)
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = false
            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect Location yok ($code)")
                }
                current = if (location.startsWith("http")) {
                    location
                } else {
                    URL(URL(current), location).toString()
                }
            } else {
                return connection
            }
        }
        throw IllegalStateException("Çok fazla yönlendirme")
    }

    private fun enableTls12OnKitKat() {
        if (Build.VERSION.SDK_INT > 20) {
            return
        }
        try {
            val context = SSLContext.getInstance("TLSv1.2")
            context.init(null, null, SecureRandom())
            HttpsURLConnection.setDefaultSSLSocketFactory(
                Tls12SocketFactory(context.socketFactory)
            )
        } catch (_: Exception) {
            // cihaz desteklemiyorsa mevcut fabrika ile dene
        }
    }

    private class Tls12SocketFactory(
        private val delegate: SSLSocketFactory
    ) : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

        override fun createSocket(s: java.net.Socket, host: String, port: Int, autoClose: Boolean) =
            patch(delegate.createSocket(s, host, port, autoClose) as SSLSocket)

        override fun createSocket(host: String, port: Int) =
            patch(delegate.createSocket(host, port) as SSLSocket)

        override fun createSocket(host: String, port: Int, localHost: java.net.InetAddress, localPort: Int) =
            patch(delegate.createSocket(host, port, localHost, localPort) as SSLSocket)

        override fun createSocket(address: java.net.InetAddress, port: Int) =
            patch(delegate.createSocket(address, port) as SSLSocket)

        override fun createSocket(
            address: java.net.InetAddress,
            port: Int,
            localAddress: java.net.InetAddress,
            localPort: Int
        ) = patch(delegate.createSocket(address, port, localAddress, localPort) as SSLSocket)

        private fun patch(socket: SSLSocket): SSLSocket {
            socket.enabledProtocols = arrayOf("TLSv1.2", "TLSv1.1", "TLSv1")
            return socket
        }
    }
}
