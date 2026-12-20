package com.arcalinki.bookmarkimport.worker.service

import com.arcalinki.bookmarkimport.domain.ImportLink
import com.arcalinki.bookmarkimport.repository.BookmarkImportRepository
import com.arcalinki.common.transaction.TransactionRunner

class CountImportThumbnailTargetsService(
    private val tx: TransactionRunner,
    private val bookmarkImportRepository: BookmarkImportRepository,
) {
    suspend fun count(): Long =
        tx.readOnly {
            bookmarkImportRepository.countThumbnailTargets(staleAfter = ImportLink.THUMBNAIL_STALE_AFTER)
        }
}
