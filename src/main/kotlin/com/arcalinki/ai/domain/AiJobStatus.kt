package com.arcalinki.ai.domain

enum class AiJobStatus(
    val description: String,
) {
    P("Pending"),
    C("Completed"),
    F("Failed"),
}
