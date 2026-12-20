package com.akalinki.bookmarkimport.worker.service

import com.akalinki.bookmarkimport.domain.ImportLink
import com.akalinki.bookmarkimport.repository.BookmarkImportRepository
import com.akalinki.common.transaction.TransactionRunner

class CountImportThumbnailTargetsService(
    private val tx: TransactionRunner,
    private val bookmarkImportRepository: BookmarkImportRepository,
) {
    suspend fun count(): Long =
        tx.readOnly {
            bookmarkImportRepository.countThumbnailTargets(staleAfter = ImportLink.THUMBNAIL_STALE_AFTER)
        }
}
