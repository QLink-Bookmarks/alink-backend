package com.qlink.ai.domain.service

import com.qlink.ai.domain.AiCommonPromptVariables
import com.qlink.ai.domain.AiPromptSpec
import com.qlink.ai.domain.AiPromptVariableInput
import kotlin.time.Instant

object AiCommonPromptVariablesDomainService {
    fun update(
        commonVariables: AiCommonPromptVariables,
        promptSpecs: List<AiPromptSpec>,
        variables: List<AiPromptVariableInput>,
        now: Instant,
    ): AiCommonPromptVariables =
        commonVariables.update(
            variables = variables,
            namesInUse = promptSpecs.flatMap { it.commonVariableNames() }.toSet(),
            now = now,
        )
}
