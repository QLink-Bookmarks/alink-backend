package com.akalinki.bookmarkimport.service

import com.akalinki.bookmarkimport.domain.BookmarkImport
import com.akalinki.bookmarkimport.domain.ImportFailure
import com.akalinki.bookmarkimport.domain.ImportFolder
import com.akalinki.bookmarkimport.domain.ImportFolderKind
import com.akalinki.bookmarkimport.domain.ImportLink
import com.akalinki.bookmarkimport.domain.service.ImportTrackDomainService
import com.akalinki.bookmarkimport.dto.GetImportDetailFailureResponse
import com.akalinki.bookmarkimport.dto.GetImportDetailFolderResponse
import com.akalinki.bookmarkimport.dto.GetImportDetailLinkResponse
import com.akalinki.bookmarkimport.dto.GetImportDetailResponse
import com.akalinki.bookmarkimport.dto.ImportItemCountsQuery
import com.akalinki.bookmarkimport.dto.ImportSummary
import com.akalinki.bookmarkimport.repository.BookmarkImportRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.folder.domain.Folder
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.user.repository.UserRepository

class GetImportDetailService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val folderRepository: FolderRepository,
    private val bookmarkImportRepository: BookmarkImportRepository,
) {
    suspend fun getImportDetail(
        loginId: Long,
        importId: Long,
    ): GetImportDetailResponse =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.IMPORT_OWNER_NOT_FOUND)

            val bookmarkImport =
                bookmarkImportRepository.findById(importId) ?: throw BusinessException(ErrorCode.IMPORT_NOT_FOUND)
            bookmarkImport.validateOwner(loginId)

            val folders = bookmarkImportRepository.findFoldersByImportId(importId)
            val currentFolderById =
                folderRepository
                    .findAllByIds(folders.map { it.folderId })
                    .associateBy { it.id }
            val linksByImportFolderId =
                bookmarkImportRepository
                    .findLinksByImportId(
                        importId,
                    ).groupBy { it.importFolderId }
            val counts =
                bookmarkImportRepository
                    .countItems(listOf(importId))
                    .single()

            GetImportDetailResponse.of(
                summary = bookmarkImport.toSummary(counts),
                folders =
                    folders.map {
                        it.toResponse(
                            currentFolderById[it.folderId],
                            linksByImportFolderId[it.id].orEmpty(),
                        )
                    } +
                        listOfNotNull(linksByImportFolderId[null]?.let(::unfiledResponse)),
                failures =
                    bookmarkImportRepository
                        .findFailuresByImportId(importId)
                        .map { it.toResponse() },
            )
        }

    private fun ImportFolder.toResponse(
        current: Folder?,
        links: List<ImportLink>,
    ): GetImportDetailFolderResponse =
        GetImportDetailFolderResponse(
            kind = kind,
            folderId = folderId,
            name = ImportTrackDomainService.folderName(folder = this, current = current),
            emoji = current?.emoji,
            links = links.map { it.toResponse() },
        )

    private fun unfiledResponse(links: List<ImportLink>): GetImportDetailFolderResponse =
        GetImportDetailFolderResponse(
            kind = ImportFolderKind.UNFILED,
            folderId = null,
            name = null,
            emoji = null,
            links = links.map { it.toResponse() },
        )

    private fun ImportLink.toResponse(): GetImportDetailLinkResponse =
        GetImportDetailLinkResponse(linkId = linkId, title = title, url = url)

    private fun ImportFailure.toResponse(): GetImportDetailFailureResponse =
        GetImportDetailFailureResponse(title = title, url = url, reason = reason)

    private fun BookmarkImport.toSummary(counts: ImportItemCountsQuery): ImportSummary =
        ImportSummary.of(
            bookmarkImport = this,
            state =
                summaryState(
                    finishedThumbnailCount = counts.finishedThumbnailCount,
                    removableLinkCount = counts.removableLinkCount,
                    removableNewFolderCount = counts.removableNewFolderCount,
                ),
        )
}
