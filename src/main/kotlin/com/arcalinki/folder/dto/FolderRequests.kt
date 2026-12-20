@file:Suppress("ktlint:standard:filename")

package com.arcalinki.folder.dto

import kotlinx.serialization.Serializable

@Serializable
data class CreateFolderRequest(
    val name: String,
    val emoji: String? = null,
    val isShared: Boolean? = null,
    val isPublic: Boolean = false,
)

@Serializable
data class UpdateFolderRequest(
    val name: String,
    val emoji: String? = null,
    val isShared: Boolean? = null,
)

@Serializable
data class TransferFolderOwnerRequest(
    val ownerId: Long,
)

@Serializable
data class SetFolderPrivacyRequest(
    val isPublic: Boolean,
)
