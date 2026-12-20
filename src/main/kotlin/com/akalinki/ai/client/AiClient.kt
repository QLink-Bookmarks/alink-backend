package com.akalinki.ai.client

import com.akalinki.ai.domain.AiProviderType
import com.akalinki.ai.dto.AiApiKeyClientRequest
import com.akalinki.ai.dto.AiApiKeyClientResponse
import com.akalinki.ai.dto.AiSummaryClientRequest

interface AiClient {
    val providerType: AiProviderType

    suspend fun send(request: AiSummaryClientRequest): AiClientReply

    suspend fun checkApiKey(request: AiApiKeyClientRequest): AiApiKeyClientResponse
}
