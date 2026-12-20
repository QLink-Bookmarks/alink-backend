package com.akalinki.bookmarkimport.service

import com.akalinki.bookmarkimport.domain.ImportSource
import com.akalinki.bookmarkimport.domain.ImportSourceFolder
import com.akalinki.bookmarkimport.domain.ImportSourceLink
import com.akalinki.bookmarkimport.domain.service.ImportPlanDomainService
import com.akalinki.bookmarkimport.dto.CreateImportPreviewFolderResponse
import com.akalinki.bookmarkimport.dto.CreateImportPreviewLinkResponse
import com.akalinki.bookmarkimport.dto.CreateImportPreviewRequest
import com.akalinki.bookmarkimport.dto.CreateImportPreviewResponse
import com.akalinki.bookmarkimport.dto.ImportPreview
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.link.repository.LinkRepository
import com.akalinki.user.repository.UserRepository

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
