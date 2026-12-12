package com.qlink.ai.domain.service

import com.qlink.ai.domain.CommonPromptVariables
import com.qlink.ai.domain.PromptSpec
import com.qlink.ai.domain.PromptVariableInput
import kotlin.time.Instant

object CommonPromptVariablesDomainService {
    fun update(
        commonVariables: CommonPromptVariables,
        promptContents: List<String>,
        variables: List<PromptVariableInput>,
        now: Instant,
    ): CommonPromptVariables =
        commonVariables.update(
            variables = variables,
            namesInUse = PromptSpec.commonVariableNamesIn(promptContents),
            now = now,
        )
}
