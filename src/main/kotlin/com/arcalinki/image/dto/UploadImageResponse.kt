package com.arcalinki.image.dto

import kotlinx.serialization.Serializable

@Serializable
data class UploadImageResponse(
    val url: String,
)
