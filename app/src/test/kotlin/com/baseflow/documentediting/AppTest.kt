package com.baseflow.documentediting

import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.testcontainers.containers.PostgreSQLContainer
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

const val ADMIN_TOKEN = "test-admin-token-0123456789"

/**
 * Seam 1: the whole app runs on a random port against a real PostgreSQL. Tests talk to it over
 * HTTP only — as GZAC (signed contract calls) or as the case-tab iframe (`/data`).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = ["app.admin-token=$ADMIN_TOKEN"],
)
@Import(AppTest.Containers::class)
abstract class AppTest {
    @TestConfiguration(proxyBeanMethods = false)
    class Containers {
        @Bean
        @ServiceConnection
        fun postgres(): PostgreSQLContainer<*> = POSTGRES

        @Bean
        @Primary
        fun testClock(): TestClock = TestClock()
    }

    companion object {
        // One container for every test class: the Spring context is cached across them too.
        val POSTGRES: PostgreSQLContainer<*> = PostgreSQLContainer("postgres:17-alpine").apply { start() }
        val GZAC = FakeGzac()
    }

    @LocalServerPort
    var port: Int = 0

    @Autowired
    lateinit var clock: TestClock

    val gzac: FakeGzac get() = GZAC

    @BeforeEach
    fun resetGzac() = GZAC.reset()

    private val http: HttpClient = HttpClient.newHttpClient()
    val signer = GzacSigner(ADMIN_TOKEN)

    fun url(path: String) = URI("http://localhost:$port$path")

    /** A call as GZAC: signed with the admin token, like `ExternalPluginHmacSigner`. */
    fun asGzac(
        method: String,
        path: String,
        body: String = "",
    ): HttpResponse<String> {
        val bytes = body.toByteArray()
        val builder =
            HttpRequest
                .newBuilder(url(path))
                .method(method, if (bytes.isEmpty()) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofByteArray(bytes))
                .header("Content-Type", "application/json")
        signer.headers(method, path, bytes, clock.instant()).forEach { (k, v) -> builder.header(k, v) }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString())
    }

    fun send(request: HttpRequest.Builder): HttpResponse<String> = http.send(request.build(), HttpResponse.BodyHandlers.ofString())
}
