package com.example.sandbox.plugins

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.encodeToString
import org.json.JSONObject
import android.util.Base64
import android.util.Log
import com.example.data.repository.InstalledKinoPlugin
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class KinoPluginRuntime(
    context: Context,
    private val network: KinoPluginNetwork = KinoPluginNetwork(),
) {
    private val appContext = context.applicationContext
    private val executionMutex = Mutex()

    suspend fun call(
        plugin: InstalledKinoPlugin,
        function: String,
        argument: JsonElement? = null,
    ): JsonElement = executionMutex.withLock {
        require(plugin.enabled) { "El plugin está desactivado." }
        require(function in plugin.manifest.capabilities) { "El plugin no declara '$function'." }
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "La ejecución segura de plugins requiere Android 10 o superior."
        }

        val timeoutMs = when {
            plugin.manifest.apiVersion >= 7 -> API_SEVEN_CALL_TIMEOUT_MS
            plugin.manifest.apiVersion == 6 -> API_SIX_CALL_TIMEOUT_MS
            function == "search" -> SEARCH_TIMEOUT_MS
            else -> CALL_TIMEOUT_MS
        }
        val execution = withContext(Dispatchers.Main.immediate) {
            PluginWebExecution(appContext, plugin, function, argument, network)
        }
        try {
            withTimeout(timeoutMs) { execution.run() }
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException(
                "El plugin tardó demasiado en responder. Revisa tu conexión o vuelve a intentarlo.",
                e,
            )
        } finally {
            withContext(Dispatchers.Main.immediate) { execution.close() }
        }
    }

    private class PluginWebExecution(
        private val context: Context,
        private val plugin: InstalledKinoPlugin,
        private val function: String,
        private val argument: JsonElement?,
        private val network: KinoPluginNetwork,
    ) {
        private val requestScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val requestCount = AtomicInteger()
        private val networkSemaphore = Semaphore(MAX_CONCURRENT_FETCHES)
        private var continuation: kotlinx.coroutines.CancellableContinuation<JsonElement>? = null
        private var webView: WebView? = null
        private var isClosed = false
        private val resultDelivered = AtomicBoolean(false)

        @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
        fun createWebView(context: Context): WebView =
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.domStorageEnabled = false
                settings.databaseEnabled = false
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
                addJavascriptInterface(Bridge(), BRIDGE_NAME)
                webChromeClient = object : WebChromeClient() {
                    override fun onPermissionRequest(request: PermissionRequest) {
                        request.deny()
                    }

                    override fun onCreateWindow(
                        view: WebView,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: android.os.Message,
                    ): Boolean = false
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean = true

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse? {
                        val scheme = request.url.scheme
                        return if (scheme == "http" || scheme == "https") {
                            WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                403,
                                "Blocked",
                                mapOf("Cache-Control" to "no-store"),
                                ByteArrayInputStream(ByteArray(0)),
                            )
                        } else {
                            null
                        }
                    }

                    @RequiresApi(Build.VERSION_CODES.O)
                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: android.webkit.RenderProcessGoneDetail,
                    ): Boolean {
                        fail(IllegalStateException("El proceso aislado del plugin terminó inesperadamente."))
                        return true
                    }
                }
            }

        suspend fun run(): JsonElement = suspendCancellableCoroutine { task ->
            continuation = task
            webView = createWebView(context)
            task.invokeOnCancellation {
                webView?.post { terminateAndDestroy() }
            }
            webView?.post {
                webView?.loadDataWithBaseURL(
                    BASE_URL,
                    createBootstrapHtml(
                        plugin.entryCode,
                        plugin.manifest.apiVersion,
                        plugin.settings,
                    ),
                    "text/html",
                    "UTF-8",
                    null,
                )
            }
        }

        fun close() {
            if (isClosed) return
            isClosed = true
            requestScope.cancel()
            terminateAndDestroy()
            continuation = null
        }

        private fun terminateAndDestroy() {
            val view = webView ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                view.webViewRenderProcess?.terminate()
            }
            view.removeJavascriptInterface(BRIDGE_NAME)
            view.stopLoading()
            view.destroy()
            webView = null
        }

        private fun fail(error: Throwable) {
            val active = continuation ?: return
            if (resultDelivered.compareAndSet(false, true) && active.isActive) {
                active.resumeWithException(error)
            }
        }

        private fun complete(value: String?, error: String?) {
            val active = continuation ?: return
            if (!active.isActive || !resultDelivered.compareAndSet(false, true)) return
            if (!error.isNullOrBlank()) {
                active.resumeWithException(IllegalStateException(error.take(MAX_ERROR_LENGTH)))
                return
            }
            try {
                val json = value?.takeIf(String::isNotBlank)?.let(Json::parseToJsonElement) ?: Json.parseToJsonElement("null")
                validatePluginResult(json)
                active.resume(json)
            } catch (e: Exception) {
                active.resumeWithException(IllegalArgumentException("La respuesta del plugin no es JSON válido.", e))
            }
        }

        private fun fetch(requestId: String, url: String, optionsJson: String) {
            if (requestId.length > 64 || requestId.isBlank()) {
                requestScope.launch {
                    respondFetchError(requestId.take(64), "El id de solicitud no es válido.")
                }
                return
            }
            if (requestCount.incrementAndGet() > MAX_REQUESTS_PER_CALL) {
                requestScope.launch {
                    respondFetchError(requestId, "El plugin superó el límite de solicitudes por llamada.")
                }
                return
            }
            requestScope.launch {
                try {
                    networkSemaphore.withPermit {
                        val options = parseFetchOptions(optionsJson)
                        val response = network.requestText(
                            url = url,
                            allowedHosts = plugin.approvedHosts,
                            method = options.method,
                            headers = options.headers,
                            body = options.body,
                            timeoutMs = options.timeoutMs,
                        )
                        respondFetch(requestId, response)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.w(TAG, "kino.fetch falló para ${plugin.manifest.id}: ${e.message}", e)
                    respondFetchError(requestId, e.message ?: "No se pudo completar la solicitud.")
                }
            }
        }

        private suspend fun respondFetch(requestId: String, response: PluginHttpResponse) {
            val payload = buildJsonObject {
                put("status", response.status)
                put("url", response.url)
                put("headers", JsonObject(response.headers.mapValues { JsonPrimitive(it.value) }))
                put("body", response.body)
                put("bodyBase64", response.bodyBase64)
            }
            postToJavascript("__resolveFetch", requestId, Json.encodeToString(payload))
        }

        private suspend fun respondFetchError(requestId: String, message: String) {
            val payload = Json.encodeToString(
                buildJsonObject { put("error", message.take(MAX_ERROR_LENGTH)) },
            )
            postToJavascript("__resolveFetch", requestId, payload)
        }

        private suspend fun postToJavascript(method: String, requestId: String, json: String) {
            withContext(Dispatchers.Main.immediate) {
                val script = "window.$method(${JSONObject.quote(requestId)},${JSONObject.quote(json)});"
                webView?.evaluateJavascript(script, null)
            }
        }

        private fun parseFetchOptions(optionsJson: String): FetchOptions {
            require(optionsJson.length <= MAX_OPTIONS_LENGTH) { "Las opciones de kino.fetch son demasiado grandes." }
            val obj = try {
                Json.parseToJsonElement(optionsJson).jsonObject
            } catch (e: Exception) {
                throw IllegalArgumentException("Las opciones de kino.fetch no son JSON válido.", e)
            }
            val method = obj.string("method")?.uppercase() ?: "GET"
            val headers = obj["headers"]?.let { headersElement ->
                val headersObj = headersElement as? JsonObject
                    ?: throw IllegalArgumentException("Los headers de kino.fetch deben ser un objeto.")
                headersObj.mapNotNull { (name, value) ->
                    val text = (value as? JsonPrimitive)?.contentOrNull
                        ?: throw IllegalArgumentException("Un header de kino.fetch no es texto.")
                    name to text
                }.toMap().toMutableMap()
            }.orEmpty().toMutableMap()
            val timeoutMs = obj["timeoutMs"]?.let { value ->
                (value as? JsonPrimitive)?.longOrNull
                    ?: throw IllegalArgumentException("timeoutMs debe ser un número entero.")
            } ?: 15_000L
            require(timeoutMs in 1_000L..30_000L) {
                "timeoutMs debe estar entre 1000 y 30000."
            }
            val body = parseFetchBody(obj["body"], headers)
            require(body == null || body.size <= MAX_FETCH_BODY_BYTES) {
                "El cuerpo supera el límite permitido."
            }
            return FetchOptions(method, headers, body, timeoutMs)
        }

        private fun parseFetchBody(
            value: JsonElement?,
            headers: MutableMap<String, String>,
        ): ByteArray? {
            if (value == null || value == JsonNull) return null
            if (value is JsonPrimitive && value.isString) {
                return value.content.toByteArray(StandardCharsets.UTF_8)
            }
            val body = value as? JsonObject
                ?: throw IllegalArgumentException("body debe ser texto o un objeto de contenido.")
            require(body.size == 1) { "body debe declarar solo una forma de contenido." }
            body["base64"]?.let { encoded ->
                val text = (encoded as? JsonPrimitive)?.contentOrNull
                    ?: throw IllegalArgumentException("body.base64 debe ser texto.")
                require(text.length <= MAX_OPTIONS_LENGTH) { "El cuerpo codificado es demasiado grande." }
                return try {
                    Base64.decode(text, Base64.DEFAULT).also {
                        require(it.size <= MAX_FETCH_BODY_BYTES) { "El cuerpo supera el límite permitido." }
                    }
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException("body.base64 no contiene Base64 válido.", e)
                }
            }
            body["json"]?.let { json ->
                require(headers.keys.none { it.equals("Content-Type", true) }) {
                    "No combines body.json con un Content-Type personalizado."
                }
                headers["Content-Type"] = "application/json"
                return json.toString().toByteArray(StandardCharsets.UTF_8)
            }
            body["form"]?.let { form ->
                val fields = form as? JsonObject
                    ?: throw IllegalArgumentException("body.form debe ser un objeto.")
                require(headers.keys.none { it.equals("Content-Type", true) }) {
                    "No combines body.form con un Content-Type personalizado."
                }
                headers["Content-Type"] = "application/x-www-form-urlencoded"
                return fields.entries.joinToString("&") { (key, fieldValue) ->
                    val content = (fieldValue as? JsonPrimitive)?.contentOrNull
                        ?: throw IllegalArgumentException("Los valores de body.form deben ser escalares.")
                    java.net.URLEncoder.encode(key, "UTF-8") + "=" +
                        java.net.URLEncoder.encode(content, "UTF-8")
                }.toByteArray(StandardCharsets.UTF_8)
            }
            throw IllegalArgumentException("body debe usar base64, json o form.")
        }

        private fun JsonObject.string(key: String): String? =
            (this[key] as? JsonPrimitive)?.contentOrNull

        private inner class Bridge {
            @android.webkit.JavascriptInterface
            fun ready(error: String?) {
                if (!error.isNullOrBlank()) {
                    fail(IllegalArgumentException(error.take(MAX_ERROR_LENGTH)))
                } else {
                    webView?.post { invokePlugin() }
                }
            }

            @android.webkit.JavascriptInterface
            fun complete(value: String?, error: String?) {
                this@PluginWebExecution.complete(value, error)
            }

            @android.webkit.JavascriptInterface
            fun fetch(requestId: String, url: String, optionsJson: String) {
                this@PluginWebExecution.fetch(requestId, url, optionsJson)
            }
        }

        private fun invokePlugin() {
            val callScript = buildString {
                append("window.__kinoCall(")
                append(JSONObject.quote(function))
                append(',')
                append(JSONObject.quote(argument?.toString() ?: "null"))
                append(").then(value=>")
                append(BRIDGE_NAME)
                append(".complete(value,null)).catch(error=>")
                append(BRIDGE_NAME)
                append(".complete(null,String(error&&error.message||error)));")
            }
            webView?.evaluateJavascript(callScript, null)
        }

        private fun createBootstrapHtml(
            entryCode: String,
            apiVersion: Int,
            settings: Map<String, String>,
        ): String {
            val code = Base64.encodeToString(entryCode.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            val settingsJson = JSONObject.quote(Json.encodeToString(settings))
            val script = """
                (() => {
                  const pending = new Map();
                  let nextId = 0;
                  const pluginSettings = JSON.parse($settingsJson);
                  const decodeBase64 = value => {
                    const binary = atob(value);
                    return Uint8Array.from(binary, c => c.charCodeAt(0));
                  };
                  window.kino = Object.freeze({
                    apiVersion: 7,
                    pluginApiVersion: $apiVersion,
                    appVersion: "1.0",
                    lang: "es-ES",
                    device: "phone",
                    config: Object.freeze({
                      get: key => Object.prototype.hasOwnProperty.call(pluginSettings, String(key))
                        ? pluginSettings[String(key)] : undefined
                    }),
                    error: (code, detail, options = {}) => {
                      const error = new Error(String(detail || code));
                      error.code = String(code);
                      if (options && options.userMessage) error.userMessage = String(options.userMessage);
                      return error;
                    },
                    log: (...args) => console.log("[Kino plugin]", ...args),
                    crypto: Object.freeze({
                      decrypt: async (algorithm, options) => {
                        if (algorithm !== "aes-256-gcm") throw new Error("Algoritmo de descifrado no soportado");
                        if (!globalThis.crypto || !globalThis.crypto.subtle) throw new Error("WebCrypto no está disponible");
                        const key = await globalThis.crypto.subtle.importKey(
                          "raw", decodeBase64(options.key),
                          { name: "AES-GCM" }, false, ["decrypt"]
                        );
                        const decrypted = await globalThis.crypto.subtle.decrypt({
                          name: "AES-GCM",
                          iv: decodeBase64(options.iv),
                          additionalData: options.aad ? decodeBase64(options.aad) : undefined,
                          tagLength: 128
                        }, key, decodeBase64(options.data));
                        const bytes = new Uint8Array(decrypted);
                        return options.outputEncoding === "base64"
                          ? btoa(String.fromCharCode(...bytes))
                          : new TextDecoder().decode(bytes);
                      }
                    }),
                    fetch: (url, options = {}) => new Promise((resolve, reject) => {
                      const id = String(++nextId);
                      pending.set(id, { resolve, reject });
                      $BRIDGE_NAME.fetch(id, String(url), JSON.stringify(options));
                    })
                  });
                  window.__resolveFetch = (id, encoded) => {
                    const waiter = pending.get(id);
                    if (!waiter) return;
                    pending.delete(id);
                    const value = JSON.parse(encoded);
                    if (value.error) {
                      waiter.reject(new Error(value.error));
                      return;
                    }
                    waiter.resolve({
                      ok: value.status >= 200 && value.status < 300,
                      status: value.status,
                      url: value.url,
                      headers: value.headers,
                      text: async () => value.body,
                      json: async () => JSON.parse(value.body),
                      base64: async () => value.bodyBase64,
                      truncated: false
                    });
                  };
                  const bytes = Uint8Array.from(atob("$code"), c => c.charCodeAt(0));
                  const source = new TextDecoder().decode(bytes);
                  import(URL.createObjectURL(new Blob([source], { type: "text/javascript" })))
                    .then(module => {
                      window.__kinoCall = async (name, argumentJson) => {
                        const fn = module[name];
                        if (typeof fn !== "function") throw new Error("El plugin no exporta " + name);
                        return JSON.stringify(await fn(JSON.parse(argumentJson)));
                      };
                      $BRIDGE_NAME.ready(null);
                    })
                    .catch(error => $BRIDGE_NAME.ready(String(error && error.message || error)));
                })();
            """.trimIndent()
            return """
                <!doctype html>
                <html><head>
                <meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline' blob:; connect-src 'none'; img-src data:; style-src 'none'; object-src 'none'; form-action 'none'; base-uri 'none'; frame-src 'none'">
                </head><body><script>$script</script></body></html>
            """.trimIndent()
        }

        private data class FetchOptions(
            val method: String,
            val headers: Map<String, String>,
            val body: ByteArray?,
            val timeoutMs: Long,
        )

        private companion object {
            const val BRIDGE_NAME = "LumaKinoBridge"
            const val BASE_URL = "https://plugin-runtime.invalid/"
            const val MAX_REQUESTS_PER_CALL = 100
            const val MAX_CONCURRENT_FETCHES = 6
            const val MAX_OPTIONS_LENGTH = 2 * 1024 * 1024
            const val MAX_ERROR_LENGTH = 1024
            const val MAX_FETCH_BODY_BYTES = 1024 * 1024
            const val TAG = "KinoPluginRuntime"

            fun validatePluginResult(value: JsonElement) {
                require(value.toString().length <= MAX_RESULT_CHARS) {
                    "La respuesta del plugin excede el límite permitido."
                }
            }

            const val MAX_RESULT_CHARS = 2 * 1024 * 1024
        }
    }

    private companion object {
        const val SEARCH_TIMEOUT_MS = 15_000L
        const val CALL_TIMEOUT_MS = 20_000L
        const val API_SIX_CALL_TIMEOUT_MS = 35_000L
        const val API_SEVEN_CALL_TIMEOUT_MS = 60_000L
    }
}
