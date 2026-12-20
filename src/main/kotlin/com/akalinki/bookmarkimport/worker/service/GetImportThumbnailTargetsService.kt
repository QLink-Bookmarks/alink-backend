package com.akalinki.bookmarkimport.worker.service

import com.akalinki.bookmarkimport.domain.ImportLink
import com.akalinki.bookmarkimport.dto.ImportThumbnailTargetQuery
import com.akalinki.bookmarkimport.repository.BookmarkImportRepository
import com.akalinki.common.transaction.TransactionRunner

class GetImportThumbnailTargetsService(
    private val tx: TransactionRunner,
    private val bookmarkImportRepository: BookmarkImportRepository,
) {
    suspend fun getTargets(size: Int): List<ImportThumbnailTargetQuery> =
        tx.readOnly {
            bookmarkImportRepository.findThumbnailTargets(staleAfter = ImportLink.THUMBNAIL_STALE_AFTER, size = size)
        }
}
