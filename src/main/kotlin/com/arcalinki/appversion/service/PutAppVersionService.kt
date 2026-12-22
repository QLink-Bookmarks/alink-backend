package com.arcalinki.appversion.service

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.domain.VersionRange
import com.arcalinki.appversion.dto.PutAppVersionRequest
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.common.transaction.TransactionRunner
import kotlin.time.Clock

class PutAppVersionService(
    private val tx: TransactionRunner,
    private val adminValidator: AppVersionAdminValidator,
    private val appVersionRepository: AppVersionRepository,
) {
    suspend fun putAppVersion(
        loginId: Long,
        id: String,
        request: PutAppVersionRequest,
    ) {
        tx.required {
            adminValidator.validate(loginId)
            val appVersion =
                AppVersion(
                    platform = AppPlatform.from(id),
                    versions =
                        VersionRange(
                            latestVersion = request.latestVersion,
                            minimumVersion = request.minimumVersion,
                        ),
                    storeUrl = request.storeUrl,
                )
            appVersionRepository.upsert(
                appVersion = appVersion,
                now =
                    Clock.System
                        .now(),
            )
        }
    }
}
