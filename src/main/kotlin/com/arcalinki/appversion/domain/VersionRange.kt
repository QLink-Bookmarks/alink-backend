package com.arcalinki.appversion.domain

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.text.compareAsDottedNumber

private val VERSION_PATTERN = Regex("[0-9]++(?:[.][0-9]++)*+")

data class VersionRange(
    val latestVersion: String,
    val minimumVersion: String?,
) {
    init {
        VERSION_PATTERN
            .matches(latestVersion)
            .requireTrue(ErrorCode.APP_VERSION_INVALID_VERSION)
        if (minimumVersion != null) {
            VERSION_PATTERN
                .matches(minimumVersion)
                .requireTrue(ErrorCode.APP_VERSION_INVALID_VERSION)
            (minimumVersion.compareAsDottedNumber(latestVersion) <= 0)
                .requireTrue(ErrorCode.APP_VERSION_MINIMUM_ABOVE_LATEST)
        }
    }
}
