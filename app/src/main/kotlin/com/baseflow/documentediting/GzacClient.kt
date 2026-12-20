package com.baseflow.documentediting

import com.fasterxml.jackson.databind.JsonNode
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import java.net.http.HttpClient
import java.time.Duration
import java.util.UUID

/** GZAC's answer to a call: a status and, when GZAC sent one, a JSON body. */
data class GzacResponse(val status: Int, val body: JsonNode?) {
    val ok get() = status in 200..299
}

/**
 * Calls GZAC as the Case Worker, with the user token GZAC minted for the iframe. GZAC applies the
 * Case Worker's own permissions (PBAC) intersected with the app's endpoint allowlist.
 * Throws [GzacUnreachableException] when GZAC gives no answer at all.
 */
@Component
class GzacClient {

    private val rest = RestClient.builder()
        .requestFactory(
            JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(TIMEOUT).build()).apply { setReadTimeout(TIMEOUT) },
        )
        .defaultStatusHandler(HttpStatusCode::isError) { _, _ -> }
        .build()

    fun introspect(gzacBaseUrl: String, userToken: String): GzacResponse =
        get(gzacBaseUrl, userToken, "/api/v1/external-plugin/user-token/introspect")

    fun caseDocuments(gzacBaseUrl: String, userToken: String, caseId: UUID): GzacResponse =
        get(gzacBaseUrl, userToken, "/api/v2/zaken-api/document/$caseId/files")

    private fun get(gzacBaseUrl: String, userToken: String, path: String): GzacResponse = try {
        rest.get()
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
    }
}

class GzacUnreachableException(cause: Throwable) : RuntimeException("GZAC did not answer", cause)
