package com.baseflow.documentediting

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity

/** The one shape of every error the app answers with: `{"error": "…"}`. */
fun errorBody(message: String): Map<String, String> = mapOf("error" to message)

fun errorResponse(
    status: HttpStatus,
    message: String,
): ResponseEntity<Any> = ResponseEntity.status(status).body(errorBody(message))
