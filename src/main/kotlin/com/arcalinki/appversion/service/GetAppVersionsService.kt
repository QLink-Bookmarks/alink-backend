package com.arcalinki.appversion.service

import com.arcalinki.appversion.dto.AppVersionResponse
import com.arcalinki.appversion.dto.AppVersionsResponse
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.common.transaction.TransactionRunner

class GetAppVersionsService(
    private val tx: TransactionRunner,
    private val adminValidator: AppVersionAdminValidator,
    private val appVersionRepository: AppVersionRepository,
) {
    suspend fun getAppVersions(loginId: Long): AppVersionsResponse =
        tx.readOnly {
            adminValidator.validate(loginId)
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
