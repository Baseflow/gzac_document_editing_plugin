package com.baseflow.documentediting

import jakarta.validation.constraints.Size
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

@Validated
@ConfigurationProperties("app")
data class AppProperties(
    /** Shared secret GZAC signs every contract call with; the "secret" entered when registering the app. */
    @field:Size(min = 16, message = "app.admin-token must be at least 16 characters")
    val adminToken: String,
)
