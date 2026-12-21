package com.arcalinki.bookmarkimport.worker.service

import com.arcalinki.bookmarkimport.domain.ImportLink
import com.arcalinki.bookmarkimport.dto.ImportThumbnailTargetQuery
import com.arcalinki.bookmarkimport.repository.BookmarkImportRepository
import com.arcalinki.common.transaction.TransactionRunner

class GetImportThumbnailTargetsService(
    private val tx: TransactionRunner,
    private val bookmarkImportRepository: BookmarkImportRepository,
) {
    suspend fun getTargets(size: Int): List<ImportThumbnailTargetQuery> =
        tx.readOnly {
            bookmarkImportRepository.findThumbnailTargets(staleAfter = ImportLink.THUMBNAIL_STALE_AFTER, size = size)
        }
}
