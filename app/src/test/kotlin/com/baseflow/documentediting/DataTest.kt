package com.baseflow.documentediting

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID

/** The case tab's calls to the app, as GZAC's iframe proxy forwards them to `/data`. */
class DataTest : AppTest() {
    private val json = jacksonObjectMapper()
    private val configurationId = UUID.randomUUID().toString()
    private val caseId = UUID.randomUUID().toString()

    @BeforeEach
    fun configure() {
        asGzac("POST", "/api/host/configurations/$configurationId", pushBody(gzacBaseUrl = gzac.baseUrl))
    }

    /** A Case Worker who opened the case tab; returns their user token. */
    private fun caseWorker(
        configuration: String = configurationId,
        validFor: Duration = Duration.ofMinutes(5),
    ): String = gzac.mintUserToken(configuration, clock.instant().plus(validFor))

    private fun asCaseTab(
        token: String?,
        path: String = "/documents",
        configuration: String = configurationId,
    ): HttpResponse<String> {
        val body =
            json.writeValueAsString(
                mapOf(
                    "configurationId" to configuration,
                    "method" to "GET",
                    "path" to path,
                    "context" to mapOf("documentId" to caseId, "pluginConfigurationId" to configuration),
                    "userToken" to token,
                ),
            )
        return send(
            HttpRequest
                .newBuilder(url("/plugins/document-editing/0.1.0/data"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)),
        )
    }

    private fun titels(response: HttpResponse<String>) = json.readTree(response.body())["content"].map { it["titel"].asText() }

    @Test
    fun `lists the Case's Documents by Titel as GZAC shows them to the Case Worker`() {
        val tokenA = caseWorker()
        gzac.documents[caseId to tokenA] = listOf(gzacDocument("Besluit"), gzacDocument("Aanvraag"))

        val response = asCaseTab(tokenA)

        assertThat(response.statusCode()).isEqualTo(200)
        assertThat(titels(response)).containsExactly("Besluit", "Aanvraag")
    }

    @Test
    fun `a Case Worker only sees the Documents GZAC lets them see`() {
        val tokenA = caseWorker()
        val tokenB = caseWorker()
        gzac.documents[caseId to tokenA] = listOf(gzacDocument("Besluit"), gzacDocument("Vertrouwelijk advies"))
        gzac.documents[caseId to tokenB] = listOf(gzacDocument("Besluit"))

        assertThat(titels(asCaseTab(tokenB))).containsExactly("Besluit")
    }

    @Test
    fun `lists every Document of a Case, not just GZAC's first page`() {
        val tokenA = caseWorker()
        val all = (1..2045).map { gzacDocument("Document $it") }
        gzac.documents[caseId to tokenA] = all

        assertThat(titels(asCaseTab(tokenA))).containsExactlyElementsOf(all.map { it["titel"] as String })
    }

    @Test
    fun `a Case GZAC refuses the Case Worker is refused`() {
        val tokenA = caseWorker()

        assertThat(asCaseTab(tokenA).statusCode()).isEqualTo(403)
    }

    @Test
    fun `a token GZAC rejects is refused with 401`() {
        assertThat(asCaseTab("forged-token").statusCode()).isEqualTo(401)
    }

    @Test
    fun `a call without token is refused with 401`() {
        assertThat(asCaseTab(null).statusCode()).isEqualTo(401)
    }

    @Test
    fun `a token for another configuration is refused with 403`() {
        val tokenA = caseWorker(configuration = UUID.randomUUID().toString())
        gzac.documents[caseId to tokenA] = listOf(gzacDocument("Besluit"))

        assertThat(asCaseTab(tokenA).statusCode()).isEqualTo(403)
    }

    @Test
    fun `a configuration without the frontend_data grant is refused with 403`() {
        val ungranted = UUID.randomUUID().toString()
        asGzac(
            "POST",
            "/api/host/configurations/$ungranted",
            pushBody(gzacBaseUrl = gzac.baseUrl, grantedCapabilities = listOf("gzac_api")),
        )
        val tokenA = caseWorker(configuration = ungranted)
        gzac.documents[caseId to tokenA] = listOf(gzacDocument("Besluit"))

        assertThat(asCaseTab(tokenA, configuration = ungranted).statusCode()).isEqualTo(403)
    }

    @Test
    fun `fails closed with 503 when GZAC cannot answer the introspection`() {
        val tokenA = caseWorker()
        gzac.introspectionStatus = 500

        assertThat(asCaseTab(tokenA).statusCode()).isEqualTo(503)
    }

    @Test
    fun `fails closed with 503 when GZAC is unreachable`() {
        val unreachable = UUID.randomUUID().toString()
        asGzac("POST", "/api/host/configurations/$unreachable", pushBody(gzacBaseUrl = "http://localhost:1"))

        assertThat(asCaseTab("never-introspected", configuration = unreachable).statusCode()).isEqualTo(503)
    }

    @Test
    fun `caches a verdict for at most 60 seconds`() {
        val tokenA = caseWorker()
        gzac.documents[caseId to tokenA] = listOf(gzacDocument("Besluit"))

        asCaseTab(tokenA)
        asCaseTab(tokenA)
        assertThat(gzac.introspections.get()).isEqualTo(1)

        clock.advance(Duration.ofSeconds(61))
        asCaseTab(tokenA)
        assertThat(gzac.introspections.get()).isEqualTo(2)
    }

    @Test
    fun `never caches a verdict past the token's expiry`() {
        val tokenA = caseWorker(validFor = Duration.ofSeconds(10))
        gzac.documents[caseId to tokenA] = listOf(gzacDocument("Besluit"))
        asCaseTab(tokenA)

        clock.advance(Duration.ofSeconds(11))
        gzac.caseWorkers.remove(tokenA)

        assertThat(asCaseTab(tokenA).statusCode()).isEqualTo(401)
    }

    @Test
    fun `an unknown data path is 404`() {
        val tokenA = caseWorker()

        assertThat(asCaseTab(tokenA, path = "/nope").statusCode()).isEqualTo(404)
    }
}
