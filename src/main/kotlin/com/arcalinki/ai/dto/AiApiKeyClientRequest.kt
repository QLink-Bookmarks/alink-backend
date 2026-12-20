package com.arcalinki.ai.dto

import com.arcalinki.ai.domain.AiProviderType

data class AiApiKeyClientRequest(
    val providerType: AiProviderType,
    val baseUrl: String,
    val apiKey: String,
)
