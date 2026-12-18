package com.qlink.ai.client

import com.qlink.ai.dto.AiSummaryClientFailureKind

internal class GeminiSummaryHttpException(
    val kind: AiSummaryClientFailureKind,
) : RuntimeException(null, null, false, false)
