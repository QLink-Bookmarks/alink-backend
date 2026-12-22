package com.arcalinki.appversion.service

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
                appVersionRepository.findListQueries().map {
                    AppVersionsResponse.Entry(
                        platform = it.platform,
                        latestVersion = it.latestVersion,
                        minimumVersion = it.minimumVersion,
                        storeUrl = it.storeUrl,
                    )
                }
            AppVersionsResponse(appVersions = appVersions)
        }
}
