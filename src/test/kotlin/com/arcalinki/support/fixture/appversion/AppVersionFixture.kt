package com.arcalinki.support.fixture.appversion

import com.arcalinki.appversion.domain.AppPlatform
import com.arcalinki.appversion.domain.AppVersion
import com.arcalinki.appversion.domain.VersionRange
import com.arcalinki.support.fixture.RandomFixture

object AppVersionFixture {
    fun randomVersion(): String = List(3) { RandomFixture.randomPositive() }.joinToString(".")

    fun randomStoreUrl(): String = "https://store.example.com/${RandomFixture.randomUuid()}"

    fun appVersion(
        platform: AppPlatform,
        latestVersion: String = randomVersion(),
        minimumVersion: String? = null,
    ): AppVersion =
        AppVersion(
            platform = platform,
            versions = VersionRange(latestVersion = latestVersion, minimumVersion = minimumVersion),
            storeUrl = randomStoreUrl(),
        )
}
