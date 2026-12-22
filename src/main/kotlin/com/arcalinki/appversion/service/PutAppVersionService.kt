package com.arcalinki.appversion.service

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.domain.VersionRange
import com.arcalinki.appversion.dto.PutAppVersionRequest
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class PutAppVersionService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val appVersionRepository: AppVersionRepository,
) {
    suspend fun putAppVersion(
        loginId: Long,
        id: String,
        request: PutAppVersionRequest,
    ) {
        tx.required {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            val platform = AppPlatform.from(id)
            val existing = appVersionRepository.findByPlatform(platform)
            val versions =
                VersionRange(
                    latestVersion = request.latestVersion,
                    minimumVersion = request.minimumVersion,
                )
            val now =
                Clock.System
                    .now()
            if (existing == null) {
                val appVersion = AppVersion(platform = platform, versions = versions, storeUrl = request.storeUrl)
                appVersionRepository.insert(appVersion = appVersion, now = now)
            } else {
                val updated = existing.update(versions = versions, storeUrl = request.storeUrl)
                appVersionRepository.update(appVersion = updated, now = now)
            }
        }
    }
}
