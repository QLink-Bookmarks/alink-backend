package com.arcalinki.bookmarkimport.service

import com.arcalinki.bookmarkimport.domain.ImportSource
import com.arcalinki.bookmarkimport.domain.ImportSourceFolder
import com.arcalinki.bookmarkimport.domain.ImportSourceLink
import com.arcalinki.bookmarkimport.domain.service.ImportPlanDomainService
import com.arcalinki.bookmarkimport.dto.CreateImportPreviewFolderResponse
import com.arcalinki.bookmarkimport.dto.CreateImportPreviewLinkResponse
import com.arcalinki.bookmarkimport.dto.CreateImportPreviewRequest
import com.arcalinki.bookmarkimport.dto.CreateImportPreviewResponse
import com.arcalinki.bookmarkimport.dto.ImportPreview
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.user.repository.UserRepository

class CreateImportPreviewService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
    private val linkRepository: LinkRepository,
) {
    suspend fun createPreview(
        loginId: Long,
        request: CreateImportPreviewRequest,
    ): CreateImportPreviewResponse =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.IMPORT_PREVIEW_OWNER_NOT_FOUND)

            ImportPlanDomainService
                .preview(
                    source = request.toSource(),
                    myFolders = folderRepository.findAllByOwnerId(loginId),
                    myUrls = linkRepository.findAllUrlsByOwnerId(loginId),
                ).toResponse()
        }

    private fun CreateImportPreviewRequest.toSource(): ImportSource =
        ImportSource(
            folders = folders.map { ImportSourceFolder(key = it.key, name = it.name) },
            links = links.map { ImportSourceLink(key = it.key, url = it.url) },
        )

    private fun ImportPreview.toResponse(): CreateImportPreviewResponse =
        CreateImportPreviewResponse(
            folders =
                folders.map {
                    CreateImportPreviewFolderResponse(
                        key = it.key,
                        matchType = it.matchType,
                        folderId = it.folderId,
                        suggestedName = it.suggestedName,
                    )
                },
            links = links.map { CreateImportPreviewLinkResponse(key = it.key, status = it.status) },
        )
}
