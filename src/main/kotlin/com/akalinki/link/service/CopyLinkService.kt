package com.akalinki.link.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.error.requireTrue
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.foldermember.repository.FolderMemberRepository
import com.akalinki.link.domain.Link
import com.akalinki.link.dto.CopyLinkRequest
import com.akalinki.link.dto.CopyLinkResponse
import com.akalinki.link.repository.LinkRepository
import com.akalinki.linkcontent.domain.ContentPriority
import com.akalinki.linkcontent.domain.LinkContent
import com.akalinki.linkcontent.repository.LinkContentRepository
import com.akalinki.linkcontent.worker.LinkContentSignal
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class CopyLinkService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
    private val folderMemberRepository: FolderMemberRepository,
    private val linkRepository: LinkRepository,
    private val linkContentRepository: LinkContentRepository,
    private val linkContentSignal: LinkContentSignal,
) {
    suspend fun copyLink(
        loginId: Long,
        linkId: Long,
        request: CopyLinkRequest,
    ): CopyLinkResponse =
        tx
            .required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.LINK_OWNER_NOT_FOUND)

                val folders =
                    folderRepository
                        .findAllByIdsForKeyShare(listOfNotNull(request.fromFolderId, request.toFolderId))
                        .associateBy { it.id }
                val source =
                    folders[request.fromFolderId]
                        ?.also { it.sharedAt ?: throw BusinessException(ErrorCode.LINK_COPY_NOT_SHARED_FOLDER) }
                        ?.also {
                            folderMemberRepository
                                .existsByFolderIdAndUserId(folderId = it.id!!, userId = loginId)
                                .requireTrue(ErrorCode.LINK_SHARED_FOLDER_ACCESS_DENIED)
                        }
                        ?: throw BusinessException(ErrorCode.LINK_SHARE_FOLDER_NOT_FOUND)

                val target =
                    request.toFolderId?.let { toFolderId ->
                        folders[toFolderId]
                            ?.also { it.validateOwner(loginId) }
                            ?: throw BusinessException(ErrorCode.LINK_TARGET_FOLDER_NOT_FOUND)
                    }

                val link =
                    linkRepository
                        .findByIdForShare(linkId)
                        ?.also { found ->
                            found.folderId
                                ?.let { (it == request.fromFolderId).requireTrue(ErrorCode.LINK_COPY_FOLDER_MISMATCH) }
                                ?: throw BusinessException(ErrorCode.LINK_COPY_LINK_FOLDER_NOT_FOUND)
                        }
                        ?: throw BusinessException(ErrorCode.LINK_NOT_FOUND)

                val copiedLink =
                    linkRepository.insert(
                        link.addToFolder(
                            newOwnerId = loginId,
                            folderId = target?.id,
                            turnsPublicAt =
                                Link.resolveNewVisibility(
                                    folderIsPublic = target?.isPublished == true,
                                    isPublic = link.isPublishedIn(source.isPublished) && target?.isPublished == true,
                                    now =
                                        Clock.System
                                            .now(),
                                ),
                        ),
                    )
                linkContentRepository.insertAll(
                    listOf(
                        LinkContent.create(
                            linkId = copiedLink.id!!,
                            sourceUrl = copiedLink.url,
                            priority = ContentPriority.INTERACTIVE,
                            now =
                                Clock.System
                                    .now(),
                        ),
                    ),
                )

                CopyLinkResponse(copiedLink.id)
            }.also { linkContentSignal.wake() }
}
