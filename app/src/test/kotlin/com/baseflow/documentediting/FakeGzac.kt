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

    data class User(val configurationId: String, val login: String, val expiresAt: Instant)

    private val json = jacksonObjectMapper()
    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0)

    /** Tokens GZAC accepts, and who they belong to. */
    val users = ConcurrentHashMap<String, User>()

    /** What GZAC lets each user see: (caseId, token) → Documents. */
    val documents = ConcurrentHashMap<Pair<String, String>, List<Map<String, Any?>>>()

    @Volatile var introspectionStatus: Int? = null
    val introspections = AtomicInteger()

    val baseUrl: String get() = "http://localhost:${server.address.port}"

    init {
        server.createContext("/api/v1/external-plugin/user-token/introspect") { exchange ->
            introspections.incrementAndGet()
            introspectionStatus?.let { return@createContext exchange.reply(it, mapOf("error" to "forced")) }
            val user = users[exchange.bearer()] ?: return@createContext exchange.reply(401, mapOf("error" to "Unauthorized"))
            exchange.reply(
                200,
                mapOf("subject" to user.login, "configurationId" to user.configurationId, "expiresAt" to user.expiresAt.toString()),
            )
        }
        server.createContext("/api/v2/zaken-api/document/") { exchange ->
            val caseId = exchange.requestURI.path.removePrefix("/api/v2/zaken-api/document/").removeSuffix("/files")
            val token = exchange.bearer() ?: return@createContext exchange.reply(401, mapOf("error" to "Unauthorized"))
            if (!users.containsKey(token)) return@createContext exchange.reply(401, mapOf("error" to "Unauthorized"))
            val visible = documents[caseId to token] ?: return@createContext exchange.reply(403, mapOf("error" to "Forbidden"))
            exchange.reply(200, page(visible))
        }
        server.start()
    }

    fun reset() {
        users.clear()
        documents.clear()
        introspectionStatus = null
        introspections.set(0)
    }

    fun stop() = server.stop(0)

    private fun page(content: List<Map<String, Any?>>) = mapOf(
        "content" to content,
        "totalElements" to content.size,
        "totalPages" to 1,
        "size" to 20,
        "number" to 0,
    )

    private fun HttpExchange.bearer(): String? =
        requestHeaders.getFirst("Authorization")?.takeIf { it.startsWith("Bearer ") }?.removePrefix("Bearer ")

    private fun HttpExchange.reply(status: Int, body: Any) {
        val bytes = json.writeValueAsBytes(body)
        responseHeaders.add("Content-Type", "application/json")
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }
}

/** A row as GZAC's `DocumentenApiDocumentDto` serialises it. */
fun gzacDocument(titel: String) = mapOf(
    "fileId" to java.util.UUID.randomUUID().toString(),
    "pluginConfigurationId" to java.util.UUID.randomUUID().toString(),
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
