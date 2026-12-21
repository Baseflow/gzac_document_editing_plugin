package com.baseflow.documentediting

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * GZAC as the app sees it over HTTP. Response shapes follow GZAC's own code:
 * `ExternalPluginUserTokenIntrospectionResource` (introspection) and `ZaakDocumentResource` v2
 * (a Spring `Page<DocumentenApiDocumentDto>` of the Case's Documents, filtered by the user's PBAC).
 */
class FakeGzac {
    data class CaseWorker(
        val configurationId: String,
        val login: String,
        val expiresAt: Instant,
    )

    private val json = jacksonObjectMapper()
    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0)

    /** User tokens GZAC accepts, and the Case Worker each belongs to. */
    val caseWorkers = ConcurrentHashMap<String, CaseWorker>()

    /**
     * Mints a user token for a Case Worker, as GZAC does when it opens the case tab. Every token is
     * new: the app caches verdicts per token for up to 60 seconds, so a reused token would carry
     * one test's verdict into the next.
     */
    fun mintUserToken(
        configurationId: String,
        expiresAt: Instant,
    ): String {
        val token = "user-token-${java.util.UUID.randomUUID()}"
        caseWorkers[token] = CaseWorker(configurationId, "case-worker-$token", expiresAt)
        return token
    }

    /** What GZAC lets each user see: (caseId, token) → Documents. */
    val documents = ConcurrentHashMap<Pair<String, String>, List<Map<String, Any?>>>()

    @Volatile var introspectionStatus: Int? = null
    val introspections = AtomicInteger()

    val baseUrl: String get() = "http://localhost:${server.address.port}"

    init {
        server.createContext("/api/v1/external-plugin/user-token/introspect") { exchange ->
            introspections.incrementAndGet()
            introspectionStatus?.let { return@createContext exchange.reply(it, mapOf("error" to "forced")) }
            val caseWorker = caseWorkers[exchange.bearer()] ?: return@createContext exchange.reply(401, mapOf("error" to "Unauthorized"))
            exchange.reply(
                200,
                mapOf(
                    "subject" to caseWorker.login,
                    "configurationId" to caseWorker.configurationId,
                    "expiresAt" to caseWorker.expiresAt.toString(),
                ),
            )
        }
        server.createContext("/api/v2/zaken-api/document/") { exchange ->
            val caseId =
                exchange.requestURI.path
                    .removePrefix("/api/v2/zaken-api/document/")
                    .removeSuffix("/files")
            val token = exchange.bearer() ?: return@createContext exchange.reply(401, mapOf("error" to "Unauthorized"))
            if (!caseWorkers.containsKey(token)) return@createContext exchange.reply(401, mapOf("error" to "Unauthorized"))
            val visible = documents[caseId to token] ?: return@createContext exchange.reply(403, mapOf("error" to "Forbidden"))
            val query =
                exchange.requestURI.query
                    .orEmpty()
                    .split("&")
                    .mapNotNull {
                        it.split("=", limit = 2).takeIf { kv -> kv.size == 2 }?.let { (k, v) -> k to v }
                    }.toMap()
            exchange.reply(200, page(visible, query["page"]?.toInt() ?: 0, query["size"]?.toInt() ?: 20))
        }
        server.start()
    }

    fun reset() {
        caseWorkers.clear()
        documents.clear()
        introspectionStatus = null
        introspections.set(0)
    }

    fun stop() = server.stop(0)

    /** A Spring `Page`, with Spring's default page size of 20 and its cap of 2000. */
    private fun page(
        all: List<Map<String, Any?>>,
        number: Int,
        requestedSize: Int,
    ): Map<String, Any?> {
        val size = requestedSize.coerceIn(1, 2000)
        return mapOf(
            "content" to all.drop(number * size).take(size),
            "totalElements" to all.size,
            "totalPages" to (all.size + size - 1) / size,
            "size" to size,
            "number" to number,
            "last" to ((number + 1) * size >= all.size),
        )
    }

    private fun HttpExchange.bearer(): String? =
        requestHeaders.getFirst("Authorization")?.takeIf { it.startsWith("Bearer ") }?.removePrefix("Bearer ")

    private fun HttpExchange.reply(
        status: Int,
        body: Any,
    ) {
        val bytes = json.writeValueAsBytes(body)
        responseHeaders.add("Content-Type", "application/json")
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }
}

/** A row as GZAC's `DocumentenApiDocumentDto` serialises it. */
fun gzacDocument(titel: String) =
    mapOf(
        "fileId" to
            java.util.UUID
                .randomUUID()
                .toString(),
        "pluginConfigurationId" to
            java.util.UUID
                .randomUUID()
                .toString(),
        "bestandsnaam" to "$titel.docx",
        "bestandsomvang" to 1234,
        "creatiedatum" to "2026-12-01T10:00:00",
        "auteur" to "Jan",
        "titel" to titel,
        "status" to "in_bewerking",
        "formaat" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "canView" to true,
        "canModify" to true,
        "canDelete" to true,
    )
