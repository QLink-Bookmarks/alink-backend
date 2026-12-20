package com.arcalinki.config

data class FlywayConfig(
    val schema: String,
    val locations: List<String>,
)
