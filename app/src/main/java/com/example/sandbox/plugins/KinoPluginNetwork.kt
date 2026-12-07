package com.example.sandbox.plugins

import android.util.Base64
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

class KinoPluginNetwork {
    private val client = OkHttpClient.Builder()
        .dns(PublicDns)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun mediaDataSourceFactory(
        allowedHosts: Collection<String>,
        headers: Map<String, String>,
    ): DataSource.Factory {
        val safeHeaders = validateHeaders(headers)
        val mediaClient = client.newBuilder()
            .followRedirects(true)
            .followSslRedirects(false)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                requireAllowedUrl(chain.request().url.toString(), allowedHosts)
                chain.proceed(chain.request())
            }
            .build()
        return OkHttpDataSource.Factory(mediaClient).setDefaultRequestProperties(safeHeaders)
    }

    suspend fun getText(
        url: String,
        allowedHosts: Collection<String>,
        maxBytes: Int,
    ): String = withContext(Dispatchers.IO) {
        require(maxBytes in 1..MAX_RESPONSE_BYTES) { "El límite de respuesta no es válido." }
        var current = requireAllowedUrl(url, allowedHosts)
        repeat(MAX_REDIRECTS + 1) { redirect ->
            val request = Request.Builder().url(current).get().build()
            client.newCall(request).execute().use { response ->
                if (response.code in REDIRECT_CODES) {
                    require(redirect < MAX_REDIRECTS) { "El servidor excedió el límite de redirecciones." }
                    val location = response.header("Location")
                        ?: throw IllegalArgumentException("La redirección no incluye una URL de destino.")
                    current = requireAllowedUrl(current.resolve(location)?.toString().orEmpty(), allowedHosts)
                    return@use
                }
                return@withContext response.readBody(maxBytes)
            }
        }
        error("No se pudo completar la solicitud.")
    }

    suspend fun requestText(
        url: String,
        allowedHosts: Collection<String>,
        method: String,
        headers: Map<String, String>,
        body: ByteArray?,
        maxBytes: Int = MAX_RESPONSE_BYTES,
        timeoutMs: Long = 15_000L,
    ): PluginHttpResponse = withContext(Dispatchers.IO) {
        require(method in SUPPORTED_METHODS) { "El método HTTP no está permitido." }
        require(maxBytes in 1..MAX_RESPONSE_BYTES) { "El límite de respuesta no es válido." }
        require(timeoutMs in 1_000L..30_000L) { "El tiempo límite de kino.fetch no es válido." }
        val safeHeaders = validateHeaders(headers)
        var current = requireAllowedUrl(url, allowedHosts)
        var currentMethod = method
        var currentBody = body
        repeat(MAX_REDIRECTS + 1) { redirect ->
            val builder = Request.Builder().url(current)
            safeHeaders.forEach { (name, value) -> builder.header(name, value) }
            val requestBody = currentBody?.toRequestBody(
                safeHeaders.entries.firstOrNull { it.key.equals("Content-Type", true) }
                    ?.value
                    ?.toMediaTypeOrNull(),
            )
            when (currentMethod) {
                "GET" -> builder.get()
                "HEAD" -> builder.head()
                "DELETE" -> builder.delete(requestBody)
                else -> builder.method(currentMethod, requestBody ?: EMPTY_BODY)
            }

            val call = client.newCall(builder.build())
            call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
            call.execute().use { response ->
                if (response.code in REDIRECT_CODES) {
                    require(redirect < MAX_REDIRECTS) { "El servidor excedió el límite de redirecciones." }
                    val location = response.header("Location")
                        ?: throw IllegalArgumentException("La redirección no incluye una URL de destino.")
                    current = requireAllowedUrl(current.resolve(location)?.toString().orEmpty(), allowedHosts)
                    if (response.code == 303 || (response.code in setOf(301, 302) && currentMethod == "POST")) {
                        currentMethod = "GET"
                        currentBody = null
                    }
                    return@use
                }
                val responseBytes = response.readBodyBytes(maxBytes)
                return@withContext PluginHttpResponse(
                    status = response.code,
                    url = current.toString(),
                    headers = response.headers.names().associate { name ->
                        name.lowercase() to response.header(name).orEmpty()
                    },
                    body = responseBytes.toString(Charsets.UTF_8),
                    bodyBase64 = Base64.encodeToString(responseBytes, Base64.NO_WRAP),
                )
            }
        }
        error("No se pudo completar la solicitud.")
    }

    fun requireAllowedUrl(url: String, allowedHosts: Collection<String>): HttpUrl {
        val parsed = url.toHttpUrlOrNull()
        require(parsed != null && parsed.isHttps && parsed.port == 443 && parsed.username.isEmpty() &&
            parsed.password.isEmpty()
        ) {
            "Solo se permiten solicitudes HTTPS públicas por el puerto 443."
        }
        require(isPublicHostname(parsed.host)) { "No se permiten hosts locales ni direcciones IP directas." }
        require(allowedHosts.any { hostPatternMatches(it, parsed.host) }) {
            "El plugin no tiene permiso para conectarse a ${parsed.host}."
        }
        return parsed
    }

    private fun hostPatternMatches(pattern: String, host: String): Boolean {
        val normalized = pattern.lowercase()
        val actual = host.lowercase()
        return if (normalized.startsWith("*.")) {
            actual.endsWith(normalized.substring(1)) && actual != normalized.substring(2)
        } else {
            actual == normalized
        }
    }

    private fun validateHeaders(headers: Map<String, String>): Map<String, String> {
        val normalizedNames = mutableSetOf<String>()
        headers.forEach { (name, value) ->
            require(name.isNotBlank() && name.length <= 128 &&
                name.all { it.isLetterOrDigit() || it in "!#$%&'*+-.^_`|~" }
            ) {
                "El plugin devolvió un nombre de header no válido."
            }
            require(name.lowercase() !in BLOCKED_HEADERS) {
                "El plugin no puede establecer el header '$name'."
            }
            require(normalizedNames.add(name.lowercase())) {
                "El plugin devolvió headers duplicados."
            }
            require(value.length <= MAX_HEADER_VALUE_LENGTH && value.none {
                it == '\r' || it == '\n' || (it < ' ' && it != '\t') || it == '\u007f'
            }) {
                "El plugin devolvió un valor de header no válido."
            }
        }
        return headers
    }

    private fun isPublicHostname(host: String): Boolean {
        val normalized = host.lowercase().trimEnd('.')
        return normalized.length <= 253 && normalized.contains('.') &&
            normalized != "localhost" && !normalized.endsWith(".local") &&
            !normalized.endsWith(".lan") && !normalized.matches(Regex("\\d{1,3}(?:\\.\\d{1,3}){3}")) &&
            !normalized.contains(':')
    }

    private fun okhttp3.Response.readBody(limit: Int): String =
        readBodyBytes(limit).toString(Charsets.UTF_8)

    private fun okhttp3.Response.readBodyBytes(limit: Int): ByteArray {
        val responseBody = body ?: return ByteArray(0)
        val advertisedLength = responseBody.contentLength()
        require(advertisedLength < 0 || advertisedLength <= limit) {
            "La respuesta del plugin excede el límite de $limit bytes."
        }
        val output = ByteArrayOutputStream(minOf(limit, 16 * 1024))
        responseBody.byteStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= limit) {
                    "La respuesta del plugin excede el límite de $limit bytes."
                }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        const val MAX_HEADER_VALUE_LENGTH = 8 * 1024
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        val SUPPORTED_METHODS = setOf("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE")
        val BLOCKED_HEADERS = setOf(
            "connection",
            "content-length",
            "host",
            "keep-alive",
            "proxy-authenticate",
            "proxy-authorization",
            "te",
            "trailer",
            "transfer-encoding",
            "upgrade",
        )
        val EMPTY_BODY = ByteArray(0).toRequestBody(null)
    }
}

data class PluginHttpResponse(
    val status: Int,
    val url: String,
    val headers: Map<String, String>,
    val body: String,
    val bodyBase64: String,
) {
    val isSuccessful: Boolean get() = status in 200..299
}

private object PublicDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = InetAddress.getAllByName(hostname).toList()
        require(addresses.isNotEmpty() && addresses.all(::isPublicAddress)) {
            "El host resuelve a una dirección de red privada o reservada."
        }
        return addresses
    }

    private fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isMulticastAddress
        ) return false
        val bytes = address.address
        if (address is Inet6Address) {
            val first = bytes[0].toInt() and 0xff
            val second = bytes[1].toInt() and 0xff
            if ((first and 0xfe) == 0xfc || (first == 0xfe && (second and 0xc0) == 0x80) ||
                bytes.take(12).all { it == 0.toByte() } && (bytes[12].toInt() and 0xff) == 0xff &&
                (bytes[13].toInt() and 0xff) == 0xff
            ) return false
            return true
        }
        if (bytes.size != 4) return false
        val a = bytes[0].toInt() and 0xff
        val b = bytes[1].toInt() and 0xff
        val c = bytes[2].toInt() and 0xff
        return when {
            a == 0 || a == 10 || a == 127 || a >= 224 -> false
            a == 100 && b in 64..127 -> false
            a == 169 && b == 254 -> false
            a == 172 && b in 16..31 -> false
            a == 192 && (b == 168 || (b == 0 && c == 0) || (b == 0 && c == 2)) -> false
            a == 192 && b == 88 && c == 99 -> false
            a == 198 && (b == 18 || b == 19 || (b == 51 && c == 100)) -> false
            a == 203 && b == 0 && c == 113 -> false
            else -> true
        }
    }
}
