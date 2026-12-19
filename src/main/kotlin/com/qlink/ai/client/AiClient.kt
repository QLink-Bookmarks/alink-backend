package com.qlink.ai.client

import com.qlink.ai.domain.AiProviderType
import com.qlink.ai.dto.AiApiKeyClientRequest
import com.qlink.ai.dto.AiApiKeyClientResponse
import com.qlink.ai.dto.AiSummaryClientRequest

interface AiClient {
    val providerType: AiProviderType

    suspend fun send(request: AiSummaryClientRequest): AiClientReply

    suspend fun checkApiKey(request: AiApiKeyClientRequest): AiApiKeyClientResponse
}
