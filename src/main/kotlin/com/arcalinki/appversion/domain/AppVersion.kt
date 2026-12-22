package com.arcalinki.appversion.domain

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.text.hasSchemeIn
import com.arcalinki.common.text.hostOrNull
import java.net.URI

private val STORE_URL_SCHEMES = setOf("https")

data class AppVersion(
    val platform: AppPlatform,
    val versions: VersionRange,
    val storeUrl: String,
) {
    init {
        val uri = runCatching { URI(storeUrl) }.getOrNull()
        (uri?.hasSchemeIn(STORE_URL_SCHEMES) == true && storeUrl.hostOrNull() != null)
            .requireTrue(ErrorCode.APP_VERSION_INVALID_STORE_URL)
    }

    fun update(
        versions: VersionRange,
        storeUrl: String,
    ): AppVersion = copy(versions = versions, storeUrl = storeUrl)
}
