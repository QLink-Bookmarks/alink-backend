package com.arcalinki.appversion.dto

import kotlinx.serialization.Serializable

@Serializable
data class PutAppVersionRequest(
    @Serializable(with = AppVersionRequestStringSerializer::class)
    val latestVersion: String,
    @Serializable(with = AppVersionRequestStringSerializer::class)
    val minimumVersion: String? = null,
    @Serializable(with = AppVersionRequestStringSerializer::class)
    val storeUrl: String,
)
