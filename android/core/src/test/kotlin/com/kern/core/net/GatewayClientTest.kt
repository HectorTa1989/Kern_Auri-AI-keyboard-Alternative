package com.kern.core.net

import com.kern.core.json.Json
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

/** A real HTTP server on localhost that behaves like the gateway, so the client is tested over real sockets. */
private class FakeGateway {
    val sessions = AtomicInteger()
    val transforms = AtomicInteger()
    @Volatile var lastBody: Map<*, *>? = null
    @Volatile var lastAuth: String? = null
    @Volatile var sessionStatus = 200
    @Volatile var validToken = "T1"
    /** Called for each transform request; writes the response. */
    @Volatile var handler: (HttpExchange, Int) -> Unit = { ex, _ -> sse(ex, listOf("""{"type":"delta","text":"Hey "}""", """{"type":"delta","text":"Sara"}""", """{"type":"done","usage":{"in":7,"out":3}}""")) }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val url: String get() = "http://127.0.0.1:${server.address.port}"

    init {
        server.createContext("/v1/session") { ex ->
            sessions.incrementAndGet()
            ex.requestBody.readBytes()
            if (sessionStatus != 200) { json(ex, sessionStatus, """{"error":{"code":"attestation","message":"x"}}""") }
            else json(ex, 200, """{"token":"$validToken","expiresIn":900}""")
        }
        server.createContext("/v1/transform") { ex ->
            val n = transforms.incrementAndGet()
            lastAuth = ex.requestHeaders.getFirst("authorization")
            lastBody = Json.parse(ex.requestBody.readBytes().toString(Charsets.UTF_8)) as Map<*, *>
            if (lastAuth != "Bearer $validToken") json(ex, 401, """{"error":{"code":"auth","message":"x"}}""") else handler(ex, n)
        }
        server.start()
    }
    fun stop() = server.stop(0)

    fun json(ex: HttpExchange, status: Int, body: String, headers: Map<String, String> = emptyMap()) {
        val b = body.toByteArray(); ex.responseHeaders.add("content-type", "application/json"); headers.forEach { (k, v) -> ex.responseHeaders.add(k, v) }
        ex.sendResponseHeaders(status, b.size.toLong()); ex.responseBody.use { it.write(b) }
    }
    fun sse(ex: HttpExchange, events: List<String>, splitBytes: Int = 0, delayMs: Long = 0, cut: Boolean = false) {
        ex.responseHeaders.add("content-type", "text/event-stream"); ex.sendResponseHeaders(200, 0)
        ex.responseBody.use { out ->
            val all = events.joinToString("") { "data: $it\n\n" }.toByteArray(Charsets.UTF_8)
            val payload = if (cut) all.copyOf(all.size - 2) else all
            var i = 0
            while (i < payload.size) {
                val n = if (splitBytes > 0) minOf(splitBytes, payload.size - i) else payload.size - i
                out.write(payload, i, n); out.flush(); i += n
                if (delayMs > 0) Thread.sleep(delayMs)
            }
        }
    }
}

class GatewayClientTest {
    private fun client(g: FakeGateway, clock: () -> Long = { System.currentTimeMillis() }) =
        GatewayClient(g.url, "android", "0.1.0", "en-US", Attestation { mapOf("deviceHint" to "test") }, clock, connectTimeoutMs = 2000, readTimeoutMs = 3000)
    private val req = TransformRequest("fix", "hey sara", before = "Hi.", after = null)
    private inline fun <T> withGateway(f: (FakeGateway) -> T): T { val g = FakeGateway(); try { return f(g) } finally { g.stop() } }
    private fun code(block: () -> Unit): GatewayException = try { block(); throw AssertionError("no exception") } catch (e: GatewayException) { e }

    @Test fun `streams deltas then done and returns the whole text`() = withGateway { g ->
        val seen = mutableListOf<TransformEvent>()
        val r = client(g).transform(req) { seen.add(it) }
        assertEquals("Hey Sara", r.text); assertEquals(7, r.tokensIn); assertEquals(3, r.tokensOut)
        assertEquals(listOf(TransformEvent.Delta("Hey "), TransformEvent.Delta("Sara"), TransformEvent.Done(7, 3)), seen)
    }

    @Test fun `sends the task, text, context and client details`() = withGateway { g ->
        client(g).transform(TransformRequest("rephrase", "hello", style = "formal", before = "Hi.", after = "Bye."))
        val b = g.lastBody!!
        assertEquals("rephrase", b["task"]); assertEquals("hello", b["text"]); assertEquals("formal", b["style"])
        assertEquals(mapOf("before" to "Hi.", "after" to "Bye."), b["context"])
        assertEquals(mapOf("platform" to "android", "app" to "0.1.0", "locale" to "en-US"), b["client"])
        assertEquals("Bearer T1", g.lastAuth)
    }

    @Test fun `omits optional fields that are not set`() = withGateway { g ->
        client(g).transform(TransformRequest("fix", "x"))
        assertFalse(g.lastBody!!.containsKey("style")); assertFalse(g.lastBody!!.containsKey("context")); assertFalse(g.lastBody!!.containsKey("targetLang"))
    }

    @Test fun `one session serves many requests until it nears expiry`() = withGateway { g ->
        var now = 0L; val c = client(g) { now }
        c.transform(req); c.transform(req); assertEquals(1, g.sessions.get())
        now = 899_000L; c.transform(req); assertEquals(2, g.sessions.get())
    }

    @Test fun `a rejected token is refreshed once and the request is retried`() = withGateway { g ->
        val c = client(g); c.transform(req)
        g.validToken = "T2"                        // the server forgot our token
        assertEquals("Hey Sara", c.transform(req).text); assertEquals(2, g.sessions.get()); assertEquals("Bearer T2", g.lastAuth)
    }

    @Test fun `a refused session surfaces as attestation`() = withGateway { g ->
        g.sessionStatus = 401
        val e = code { client(g).transform(req) }; assertEquals("attestation", e.code); assertEquals("Couldn't verify this device. Update Kern and try again.", e.userMessage)
    }

    @Test fun `error responses carry their code and retry time`() = withGateway { g ->
        g.handler = { ex, _ -> g.json(ex, 429, """{"error":{"code":"rate","message":"x","retryAfterSec":50}}""", mapOf("retry-after" to "50")) }
        val e = code { client(g).transform(req) }; assertEquals("rate", e.code); assertEquals(50, e.retryAfterSec); assertTrue(e.sent)
        g.handler = { ex, _ -> g.json(ex, 429, """{"error":{"code":"quota","message":"x"}}""") }
        assertEquals("quota", code { client(g).transform(req) }.code)
        g.handler = { ex, _ -> g.json(ex, 400, """{"error":{"code":"too_long","message":"x"}}""") }
        assertEquals("That text is too long. Select a shorter part.", code { client(g).transform(req) }.userMessage)
    }

    @Test fun `a non-json error still becomes a provider error`() = withGateway { g ->
        g.handler = { ex, _ -> val b = "<html>bad gateway</html>".toByteArray(); ex.sendResponseHeaders(502, b.size.toLong()); ex.responseBody.use { it.write(b) } }
        assertEquals("provider", code { client(g).transform(req) }.code)
    }

    @Test fun `an error event in the stream is raised after the deltas that came before`() = withGateway { g ->
        g.handler = { ex, _ -> g.sse(ex, listOf("""{"type":"delta","text":"Hey"}""", """{"type":"error","code":"provider"}""")) }
        val seen = mutableListOf<String>()
        val e = code { client(g).transform(req) { if (it is TransformEvent.Delta) seen.add(it.text) } }
        assertEquals("provider", e.code); assertEquals(listOf("Hey"), seen)
    }

    @Test fun `a stream that stops before done is a read failure`() = withGateway { g ->
        g.handler = { ex, _ -> g.sse(ex, listOf("""{"type":"delta","text":"Hey"}"""), cut = true) }
        assertEquals("network_read", code { client(g).transform(req) }.code)
        g.handler = { ex, _ -> g.sse(ex, listOf("""{"type":"delta","text":"Hey"}""")) }
        assertEquals("network_read", code { client(g).transform(req) }.code)
    }

    @Test fun `multi byte characters split across packets arrive intact`() = withGateway { g ->
        val text = "Xin chào 👋 日本語 café"
        g.handler = { ex, _ -> g.sse(ex, listOf(Json.write(mapOf("type" to "delta", "text" to text)), """{"type":"done","usage":{"in":1,"out":1}}"""), splitBytes = 1, delayMs = 0) }
        assertEquals(text, client(g).transform(req).text)
    }

    @Test fun `nothing listening means the text never left`() {
        val g = FakeGateway(); val c = client(g); g.stop()
        val e = code { c.transform(req) }; assertEquals("network", e.code); assertFalse(e.sent); assertEquals("Couldn't reach the server. Your text wasn't sent.", e.userMessage)
    }

    @Test fun `cancelling stops a slow stream quickly`() = withGateway { g ->
        g.handler = { ex, _ -> try { g.sse(ex, List(200) { """{"type":"delta","text":"x"}""" } + """{"type":"done","usage":{"in":1,"out":1}}""", splitBytes = 40, delayMs = 20) } catch (e: java.io.IOException) { } }
        val cancel = Cancel(); var first = 0L; val start = System.nanoTime()
        val e = code { client(g).transform(req, cancel) { if (it is TransformEvent.Delta && first == 0L) { first = System.nanoTime(); cancel.cancel() } } }
        assertEquals("cancelled", e.code); assertEquals("", e.userMessage)
        assertTrue("took ${(System.nanoTime() - start) / 1_000_000} ms", (System.nanoTime() - start) / 1_000_000 < 2000)
    }

    @Test fun `a malformed event is an error and never silently skipped`() = withGateway { g ->
        g.handler = { ex, _ -> g.sse(ex, listOf("""{"type":"delta","text":"Hey"}""", "this is not json", """{"type":"done","usage":{"in":1,"out":1}}""")) }
        assertEquals("provider", code { client(g).transform(req) }.code)
    }

    @Test fun `unknown error codes fall back to a safe message`() {
        assertEquals("Something went wrong on our side. Try again.", UserMessages.forCode("martian")); assertNull(null)
    }
}
