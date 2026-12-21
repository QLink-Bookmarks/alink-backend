package com.arcalinki.user.service

import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.auth.repository.AuthProviderRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requirePresent
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.dto.GetMySettingsResponse
import com.arcalinki.user.dto.UserAiSettingsResponse
import com.arcalinki.user.dto.UserAuthProviderResponse
import com.arcalinki.user.dto.UserBehaviorSettingsResponse
import com.arcalinki.user.dto.UserDefaultModelResponse
import com.arcalinki.user.dto.UserDefaultProviderResponse
import com.arcalinki.user.dto.UserDisplaySettingsResponse
import com.arcalinki.user.repository.UserRepository

class GetMySettingsService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val availableModelRepository: AvailableModelRepository,
    private val authProviderRepository: AuthProviderRepository,
) {
    suspend fun getMySettings(loginId: Long): GetMySettingsResponse =
        tx.readOnly {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            val defaultProvider =
                user.defaultAiProviderId
                    ?.let { aiProviderRepository.findById(it) }
            val defaultModel =
                user.defaultModelId
                    ?.let { availableModelRepository.findById(it) }
            val authProviders = authProviderRepository.findAllByUserId(loginId)

            GetMySettingsResponse(
                display =
                    UserDisplaySettingsResponse(
                        theme = user.theme.responseName,
                        accent = user.accent.responseName,
                    ),
                behavior =
                    UserBehaviorSettingsResponse(
                        allowsReminderNotification = user.allowsReminder,
                        entryScreen = user.entryScreen.name,
                        isForgottenExclusionConfirmSkipped = user.isForgottenExclusionConfirmSkipped,
                    ),
                ai =
                    UserAiSettingsResponse(
                        defaultProvider =
                            UserDefaultProviderResponse(
                                id = defaultProvider?.id,
                                type =
                                    defaultProvider
                                        ?.type
                                        ?.name,
                            ),
                        defaultModel =
                            UserDefaultModelResponse(
                                id = defaultModel?.id,
                                model = defaultModel?.model,
                            ),
                    ),
                providers =
                    authProviders.map {
                        UserAuthProviderResponse(
                            id =
                                it.id
                                    .requirePresent(ErrorCode.USER_SETTINGS_PROVIDER_ID_REQUIRED),
                            type = it.providerType.name,
                        )
                    },
            )
        }
}
