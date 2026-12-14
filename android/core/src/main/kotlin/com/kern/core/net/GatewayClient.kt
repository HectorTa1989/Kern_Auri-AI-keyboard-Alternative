package com.kern.core.net

import com.kern.core.json.Json
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class TransformRequest(
    val task: String, val text: String, val style: String? = null, val targetLang: String? = null,
    val before: String? = null, val after: String? = null,
)

sealed interface TransformEvent {
    data class Delta(val text: String) : TransformEvent
    data class Done(val tokensIn: Int, val tokensOut: Int) : TransformEvent
}

data class TransformResult(val text: String, val tokensIn: Int, val tokensOut: Int)

/**
 * A failure the person can be told about. [code] is a gateway error code, or `network` (the request never left),
 * or `network_read` (it left but the answer was cut off). [sent] says whether the text may have reached the server.
 */
class GatewayException(val code: String, val retryAfterSec: Int? = null, val sent: Boolean = true) : Exception(code) {
    val userMessage: String get() = UserMessages.forCode(code)
}

object UserMessages {
    private val m = mapOf(
        "quota" to "You've used today's free allowance. It resets at midnight.",
        "rate" to "Too many requests. Try again in a moment.",
        "too_long" to "That text is too long. Select a shorter part.",
        "unsupported" to "That isn't supported yet.",
        "provider" to "Something went wrong on our side. Try again.",
        "attestation" to "Couldn't verify this device. Update Kern and try again.",
        "bad_request" to "Something went wrong. Update Kern and try again.",
        "auth" to "Please try again.",
        "network" to "Couldn't reach the server. Your text wasn't sent.",
        "network_read" to "Something went wrong on our side. Try again.",
        "cancelled" to "",
    )
    fun forCode(code: String): String = m[code] ?: m.getValue("provider")
}

/** Lets the caller stop a request that is in flight, for example when the person taps away. */
class Cancel {
    @Volatile var cancelled = false
        private set
    @Volatile private var onCancel: (() -> Unit)? = null
    internal fun attach(f: () -> Unit) { onCancel = f; if (cancelled) f() }
    fun cancel() { cancelled = true; onCancel?.invoke() }
}

/** Proves this install is a genuine Kern install. Real Play Integrity is not implemented; see docs/gateway-setup.md. */
fun interface Attestation { fun payload(): Map<String, Any?> }

/** Blocking client. Call it from a background thread. Pure JDK: HttpURLConnection and the core JSON and SSE code. */
class GatewayClient(
    private val baseUrl: String,
    private val platform: String,
    private val appVersion: String,
    private val locale: String,
    private val attestation: Attestation,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 30_000,
) : GatewayPort {
    private var token: String? = null
    private var tokenExpiresAt = 0L

    private fun url(path: String) = URL(baseUrl.trimEnd('/') + path)

    private fun open(path: String, bearer: String?, body: String): HttpURLConnection {
        val c = url(path).openConnection() as HttpURLConnection
        c.connectTimeout = connectTimeoutMs; c.readTimeout = readTimeoutMs
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("content-type", "application/json"); c.setRequestProperty("accept", "application/json, text/event-stream")
        if (bearer != null) c.setRequestProperty("authorization", "Bearer $bearer")
        try { c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) } }
        catch (e: IOException) { c.disconnect(); throw GatewayException("network", null, sent = false) }
        return c
    }

    private fun failure(c: HttpURLConnection, status: Int): GatewayException {
        val text = runCatching { (c.errorStream ?: c.inputStream).readBytes().toString(Charsets.UTF_8) }.getOrDefault("")
        val err = runCatching { (Json.parse(text) as Map<*, *>)["error"] as Map<*, *> }.getOrNull()
        val code = err?.get("code") as? String ?: if (status == 401) "auth" else "provider"
        return GatewayException(code, (err?.get("retryAfterSec") as? Long)?.toInt() ?: c.getHeaderField("retry-after")?.toIntOrNull())
    }

    private fun ensureSession(force: Boolean = false): String {
        val t = token
        if (!force && t != null && clock() < tokenExpiresAt - 30_000) return t
        val body = Json.write(mapOf("platform" to platform, "attestation" to attestation.payload(), "app" to appVersion))
        val c = open("/v1/session", null, body)
        try {
            val status = try { c.responseCode } catch (e: IOException) { throw GatewayException("network_read") }
            if (status != 200) throw failure(c, status)
            val m = Json.parse(c.inputStream.readBytes().toString(Charsets.UTF_8)) as Map<*, *>
            token = m["token"] as String
            tokenExpiresAt = clock() + (m["expiresIn"] as Long) * 1000
            return token!!
        } finally { c.disconnect() }
    }

    private fun payload(r: TransformRequest): String {
        val m = linkedMapOf<String, Any?>("task" to r.task, "text" to r.text, "client" to mapOf("platform" to platform, "app" to appVersion, "locale" to locale))
        r.style?.let { m["style"] = it }
        r.targetLang?.let { m["targetLang"] = it }
        if (r.before != null || r.after != null) m["context"] = listOfNotNull(r.before?.let { "before" to it }, r.after?.let { "after" to it }).toMap()
        return Json.write(m)
    }

    /**
     * Runs one transform, calling [onEvent] for every delta as it arrives, and returns the whole text. Refreshes the
     * session once if the token was rejected. Throws [GatewayException] for anything the person should hear about.
     */
    override fun transform(req: TransformRequest, cancel: Cancel, onEvent: (TransformEvent) -> Unit): TransformResult {
        var retried = false
        while (true) {
            val bearer = ensureSession(force = retried)
            val c = open("/v1/transform", bearer, payload(req))
            cancel.attach { runCatching { c.disconnect() } }
            try {
                val status = try { c.responseCode } catch (e: IOException) { if (cancel.cancelled) throw GatewayException("cancelled") else throw GatewayException("network_read") }
                if (status == 401 && !retried) { retried = true; token = null; continue }
                if (status != 200) throw failure(c, status)
                return readStream(c, cancel, onEvent)
            } finally { c.disconnect() }
        }
    }

    fun transform(req: TransformRequest, onEvent: (TransformEvent) -> Unit = {}): TransformResult = transform(req, Cancel(), onEvent)

    private fun readStream(c: HttpURLConnection, cancel: Cancel, onEvent: (TransformEvent) -> Unit): TransformResult {
        val parser = SseParser()
        val out = StringBuilder()
        var tin = 0; var tout = 0; var done = false
        try {
            InputStreamReader(c.inputStream, Charsets.UTF_8).use { r ->
                val buf = CharArray(1024)
                while (!done) {
                    val n = r.read(buf)
                    if (n < 0) break
                    for (data in parser.feed(String(buf, 0, n))) {
                        val m = try { Json.parse(data) as Map<*, *> } catch (e: Exception) { throw GatewayException("provider") }   // never skip an event silently
                        when (m["type"]) {
                            "delta" -> { val t = m["text"] as String; out.append(t); onEvent(TransformEvent.Delta(t)) }
                            "done" -> { val u = m["usage"] as? Map<*, *>; tin = (u?.get("in") as? Long)?.toInt() ?: 0; tout = (u?.get("out") as? Long)?.toInt() ?: 0; done = true; onEvent(TransformEvent.Done(tin, tout)) }
                            "error" -> throw GatewayException((m["code"] as? String) ?: "provider")
                        }
                    }
                }
            }
        } catch (e: IOException) {
            if (cancel.cancelled) throw GatewayException("cancelled")
            throw GatewayException("network_read")
        }
        if (cancel.cancelled) throw GatewayException("cancelled")
        if (!done) throw GatewayException("network_read")
        return TransformResult(out.toString(), tin, tout)
    }
}
