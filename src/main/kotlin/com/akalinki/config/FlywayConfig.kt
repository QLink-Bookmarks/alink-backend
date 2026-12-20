package com.akalinki.config

data class FlywayConfig(
    val schema: String,
    val locations: List<String>,
)
