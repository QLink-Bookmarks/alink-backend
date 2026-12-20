package com.arcalinki.user.service

import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.domain.UserAccent
import com.arcalinki.user.domain.UserEntryScreen
import com.arcalinki.user.domain.UserTheme
import com.arcalinki.user.dto.UpdateMySettingsRequest
import com.arcalinki.user.repository.UserRepository

class UpdateMySettingsService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val availableModelRepository: AvailableModelRepository,
) {
    suspend fun updateMySettings(
        loginId: Long,
        request: UpdateMySettingsRequest,
    ) {
        tx.required {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            val theme =
                request.theme
                    ?.let { UserTheme.fromRequestName(it) }
            val accent =
                request.accent
                    ?.let { UserAccent.fromRequestName(it) }
            val entryScreen =
                request.entryScreen
                    ?.let { UserEntryScreen.fromRequestName(it) }

            val targetProviderId = request.defaultProviderId ?: user.defaultAiProviderId
            val targetModelId = request.defaultModelId ?: user.defaultModelId
            val targetModel =
                targetModelId?.let { modelId ->
                    availableModelRepository.findById(modelId) ?: throw BusinessException(ErrorCode.AI_MODEL_NOT_FOUND)
                }

            request.defaultProviderId?.let {
                val provider =
                    aiProviderRepository.findById(it) ?: throw BusinessException(ErrorCode.AI_PROVIDER_NOT_FOUND)
                provider.validateActive()
            }
            if (request.defaultModelId != null) {
                targetModel?.validateActive()
                val provider =
                    aiProviderRepository.findById(targetModel!!.providerId)
                        ?: throw BusinessException(ErrorCode.AI_PROVIDER_NOT_FOUND)
                provider.validateActive()
            }
            targetProviderId?.let { providerId -> targetModel?.validateProvider(providerId) }

            val changed =
                user.changeSettings(
                    theme = theme,
                    accent = accent,
                    allowsReminder = request.allowsReminder,
                    defaultAiProviderId = request.defaultProviderId,
                    defaultModelId = request.defaultModelId,
                    entryScreen = entryScreen,
                    isForgottenExclusionConfirmSkipped = request.isForgottenExclusionConfirmSkipped,
                )

            if (!user.hasSameSettings(changed)) {
                userRepository.update(changed)
            }
        }
    }
}
