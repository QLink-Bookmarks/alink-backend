package com.qlink.ai.dto

import com.qlink.ai.domain.AiProviderType

data class AiApiKeyClientRequest(
    val providerType: AiProviderType,
    val baseUrl: String,
    val apiKey: String,
)
