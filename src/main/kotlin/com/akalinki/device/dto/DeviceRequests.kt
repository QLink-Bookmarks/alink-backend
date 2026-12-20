@file:Suppress("ktlint:standard:filename")

package com.akalinki.device.dto

import kotlinx.serialization.Serializable

@Serializable
data class PutDeviceRequest(
    val platform: String,
    val token: String,
)
