package com.arcalinki.link.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.link.dto.LinkPrivacyResponse
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class SetLinkPrivacyService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
) {
    suspend fun setPrivacy(
        loginId: Long,
        linkId: Long,
        isPublic: Boolean,
    ): LinkPrivacyResponse =
        tx.required {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)
            val link = linkRepository.findByIdForUpdate(linkId) ?: throw BusinessException(ErrorCode.LINK_NOT_FOUND)
            link.validateOwner(loginId)

            val folderIsPublic =
                link.folderId
                    ?.let {
                        folderRepository
                            .findById(it)
                            ?.isPublished
                    } == true
            val turnsPublicAt =
                link.resolveUpdatedVisibility(
                    sourceIsPublic = folderIsPublic,
                    targetIsPublic = folderIsPublic,
                    isPublic = isPublic,
                    now =
                        Clock.System
                            .now(),
                )
            if (turnsPublicAt != link.turnsPublicAt) {
                linkRepository.updateVisibility(linkId = linkId, turnsPublicAt = turnsPublicAt)
            }
            LinkPrivacyResponse(isPublic = turnsPublicAt != null)
        }
}
