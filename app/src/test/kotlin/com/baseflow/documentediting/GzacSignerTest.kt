package com.baseflow.documentediting

import com.fasterxml.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** The test signer must agree with Valtimo's independent openssl vectors, or every signed test is suspect. */
class GzacSignerTest {
    @Test
    fun `signs like GZAC for every golden vector`() {
        val fixture = javaClass.getResourceAsStream("/hmac-vectors.json")!!.use(ObjectMapper()::readTree)
        val signer = GzacSigner(fixture["secret"].asText())

        fixture["vectors"].forEach { v ->
            assertThat(signer.sign(v["method"].asText(), v["path"].asText(), v["timestamp"].asText(), v["body"].asText().toByteArray()))
                .describedAs(v["name"].asText())
                .isEqualTo(v["expectedSignature"].asText())
        }
    }
}
