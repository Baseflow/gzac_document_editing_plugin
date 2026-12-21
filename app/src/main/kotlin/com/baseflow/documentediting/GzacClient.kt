package com.baseflow.documentediting

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import java.net.http.HttpClient
import java.time.Duration
import java.util.UUID

/**
 * GZAC's answer to a call: a status and, when GZAC sent one, a JSON body. Callers decide what an
 * answer means through these predicates, never by comparing status codes themselves.
 */
data class GzacResponse(
    val status: Int,
    val body: JsonNode?,
) {
    val ok get() = status in 200..299

    /** GZAC refused the token or the Case Worker's permissions. */
    val refused get() = status == 401 || status == 403

    val notFound get() = status == 404
}

/**
 * Calls GZAC as the Case Worker, with the user token GZAC minted for the iframe. GZAC applies the
 * Case Worker's own permissions (PBAC) intersected with the app's endpoint allowlist.
 * Throws [GzacUnreachableException] when GZAC gives no answer at all.
 */
@Component
class GzacClient {
    private val rest =
        RestClient
            .builder()
            .requestFactory(
                JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(TIMEOUT).build()).apply { setReadTimeout(TIMEOUT) },
            ).defaultStatusHandler(HttpStatusCode::isError) { _, _ -> }
            .build()

    fun introspect(
        gzacBaseUrl: String,
        userToken: String,
    ): GzacResponse = get(gzacBaseUrl, userToken, "/api/v1/external-plugin/user-token/introspect")

    /**
     * Every Document of the Case that GZAC shows the Case Worker. GZAC pages the list; this walks
     * all pages and answers with their rows as one array, or with the first page GZAC refused.
     */
    fun caseDocuments(
        gzacBaseUrl: String,
        userToken: String,
        caseId: UUID,
    ): GzacResponse {
        val rows = JsonNodeFactory.instance.arrayNode()
        for (page in 0 until MAX_PAGES) {
            val response = get(gzacBaseUrl, userToken, "/api/v2/zaken-api/document/$caseId/files?page=$page&size=$PAGE_SIZE")
            if (!response.ok) return response
            val content = response.body?.get("content")
            content?.forEach(rows::add)
            if (content == null || content.isEmpty || response.body["last"]?.asBoolean(true) != false) break
        }
        return GzacResponse(200, rows)
    }

    private fun get(
        gzacBaseUrl: String,
        userToken: String,
        path: String,
    ): GzacResponse =
        try {
            rest
                .get()
                .uri(gzacBaseUrl.trimEnd('/') + path)
                .accept(MediaType.APPLICATION_JSON)
                .headers { it.setBearerAuth(userToken) }
                .exchange { _, response ->
                    val body = runCatching { response.bodyTo(JsonNode::class.java) }.getOrNull()
                    GzacResponse(response.statusCode.value(), body)
                }!!
        } catch (e: org.springframework.web.client.ResourceAccessException) {
            throw GzacUnreachableException(e)
        }

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(5)

        /** Spring Data's default cap on a requested page size. */
        const val PAGE_SIZE = 2000

        /** A guard against a GZAC that never reports its last page. */
        const val MAX_PAGES = 100
    }
}

class GzacUnreachableException(
    cause: Throwable,
) : RuntimeException("GZAC did not answer", cause)
