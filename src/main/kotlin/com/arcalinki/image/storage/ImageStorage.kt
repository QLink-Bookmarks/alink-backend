package com.arcalinki.image.storage

import com.arcalinki.image.domain.ImagePurpose

interface ImageStorage {
    suspend fun upload(
        purpose: ImagePurpose,
        key: String,
        bytes: ByteArray,
        contentType: String,
    )
}
