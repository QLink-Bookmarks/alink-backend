@file:OptIn(ExperimentalUuidApi::class)

package com.arcalinki.support.fixture

import com.arcalinki.bookmarkimport.dto.CreateImportFolderRequest
import com.arcalinki.bookmarkimport.dto.CreateImportLinkRequest
import com.arcalinki.bookmarkimport.dto.CreateImportPreviewFolderRequest
import com.arcalinki.bookmarkimport.dto.CreateImportPreviewLinkRequest
import com.arcalinki.bookmarkimport.dto.CreateImportPreviewRequest
import com.arcalinki.bookmarkimport.dto.CreateImportRequest
import com.arcalinki.bookmarkimport.dto.CreateImportReversalRequest
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

object ImportRequestFixture {
    fun randomFolderName(): String = "${RandomFixture.randomSentenceWithMax(80)} ${RandomFixture.randomId()}"

    fun createPreviewFolderRequest(
        key: String = ImportFixture.randomKey(),
        name: String = randomFolderName(),
    ): CreateImportPreviewFolderRequest = CreateImportPreviewFolderRequest(key = key, name = name)

    fun createPreviewLinkRequest(
        key: String = ImportFixture.randomKey(),
        url: String = ImportFixture.randomUniqueUrl(),
    ): CreateImportPreviewLinkRequest = CreateImportPreviewLinkRequest(key = key, url = url)

    fun createPreviewRequest(
        folders: List<CreateImportPreviewFolderRequest> = emptyList(),
        links: List<CreateImportPreviewLinkRequest> = listOf(createPreviewLinkRequest()),
    ): CreateImportPreviewRequest = CreateImportPreviewRequest(folders = folders, links = links)

    fun createFolderRequest(
        key: String = ImportFixture.randomKey(),
        folderId: Long? = null,
        name: String = randomFolderName(),
        createdAt: Instant? = null,
    ): CreateImportFolderRequest =
        CreateImportFolderRequest(
            key = key,
            folderId = folderId,
            name = name,
            createdAt = createdAt,
        )

    fun createLinkRequest(
        key: String = ImportFixture.randomKey(),
        url: String = ImportFixture.randomUniqueUrl(),
        title: String = RandomFixture.randomSentenceWithMax(300),
        folderKey: String? = null,
        createdAt: Instant? = null,
    ): CreateImportLinkRequest =
        CreateImportLinkRequest(
            key = key,
            url = url,
            title = title,
            folderKey = folderKey,
            createdAt = createdAt,
        )

    fun createLinkRequestsIn(
        folder: CreateImportFolderRequest?,
        count: Int,
    ): List<CreateImportLinkRequest> = List(count) { createLinkRequest(folderKey = folder?.key) }

    fun createImportRequest(
        clientRequestId: Uuid = Uuid.random(),
        fileName: String = ImportFixture.randomFileName(),
        folders: List<CreateImportFolderRequest> = emptyList(),
        links: List<CreateImportLinkRequest> = listOf(createLinkRequest()),
    ): CreateImportRequest =
        CreateImportRequest(
            clientRequestId = clientRequestId,
            fileName = fileName,
            folders = folders,
            links = links,
        )

    fun createReversalRequest(
        linkIds: List<Long> = emptyList(),
        folderIds: List<Long> = emptyList(),
    ): CreateImportReversalRequest = CreateImportReversalRequest(linkIds = linkIds, folderIds = folderIds)
}
