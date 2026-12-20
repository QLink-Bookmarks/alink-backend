package com.akalinki.image.storage

import com.akalinki.image.domain.ImagePurpose

interface ImageStorage {
    suspend fun upload(
        purpose: ImagePurpose,
        key: String,
        bytes: ByteArray,
        contentType: String,
    )
}
