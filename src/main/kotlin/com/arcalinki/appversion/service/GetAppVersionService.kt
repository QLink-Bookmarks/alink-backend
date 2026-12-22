package com.arcalinki.appversion.service

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.dto.AppVersionResponse
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner

class GetAppVersionService(
    private val tx: TransactionRunner,
    private val appVersionRepository: AppVersionRepository,
) {
    suspend fun getAppVersion(id: String): AppVersionResponse =
        tx.readOnly {
            val platform = AppPlatform.from(id)
            val version =
                appVersionRepository.findQuery(platform) ?: throw BusinessException(ErrorCode.APP_VERSION_NOT_FOUND)
            AppVersionResponse(
                latestVersion = version.latestVersion,
                minimumVersion = version.minimumVersion,
                storeUrl = version.storeUrl,
            )
        }
}
