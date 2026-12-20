package com.akalinki.image.dto

import kotlinx.serialization.Serializable

@Serializable
data class UploadImageResponse(
    val url: String,
)
