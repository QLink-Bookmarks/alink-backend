@file:Suppress("ktlint:standard:filename")

package com.arcalinki.device.dto

import kotlinx.serialization.Serializable

@Serializable
data class PutDeviceResponse(
    val id: Long,
)
