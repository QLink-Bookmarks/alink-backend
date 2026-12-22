package com.arcalinki.appversion.service

import com.arcalinki.appversion.dto.AppVersionResponse
import com.arcalinki.appversion.dto.AppVersionsResponse
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.user.repository.UserRepository

class GetAppVersionsService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val appVersionRepository: AppVersionRepository,
) {
    suspend fun getAppVersions(loginId: Long): AppVersionsResponse =
        tx.readOnly {
            userRepository
                .findById(loginId)
                ?.validateAdmin()
                ?: throw BusinessException(ErrorCode.USER_NOT_FOUND)
            val appVersions =
                appVersionRepository.findAll().map {
                    AppVersionResponse(
                        platform = it.platform,
                        latestVersion = it.versions.latestVersion,
                        minimumVersion = it.versions.minimumVersion,
                        storeUrl = it.storeUrl,
                    )
                }
            AppVersionsResponse(appVersions = appVersions)
        }
}
