package com.arcalinki.ai.client

import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.dto.AiApiKeyClientRequest
import com.arcalinki.ai.dto.AiApiKeyClientResponse
import com.arcalinki.ai.dto.AiSummaryClientRequest

interface AiClient {
    val providerType: AiProviderType

    suspend fun send(request: AiSummaryClientRequest): AiClientReply

    suspend fun checkApiKey(request: AiApiKeyClientRequest): AiApiKeyClientResponse
}
