package com.akalinki.ai.dto

import com.akalinki.ai.domain.AiProviderType

data class AiApiKeyClientRequest(
    val providerType: AiProviderType,
    val baseUrl: String,
    val apiKey: String,
)
