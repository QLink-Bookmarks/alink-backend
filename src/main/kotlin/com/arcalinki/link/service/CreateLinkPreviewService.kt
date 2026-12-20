package com.arcalinki.link.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.client.LinkPreviewCaller
import com.arcalinki.link.client.LinkPreviewExtraction
import com.arcalinki.link.client.LinkPreviewMode
import com.arcalinki.link.client.LinkPreviewResult
import com.arcalinki.link.client.LinkPreviewSyncClient
import com.arcalinki.link.dto.CreateLinkPreviewResponse
import com.arcalinki.user.repository.UserRepository
import java.net.URI

class CreateLinkPreviewService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val previewClient: LinkPreviewSyncClient,
    private val urlResolver: PreviewImageUrlResolver,
) {
    suspend fun createPreview(
        loginId: Long,
        url: String,
    ): CreateLinkPreviewResponse {
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.LINK_PREVIEW_OWNER_NOT_FOUND)
        }
        if (!isAbsoluteHttpUrl(url)) throw BusinessException(ErrorCode.LINK_PREVIEW_URL_INVALID)

        val extraction =
            previewClient.extract(
                url = url,
                mode = LinkPreviewMode.PREVIEW,
                caller = LinkPreviewCaller.LINK_PREVIEW,
            )
        return createResponse(url = url, result = (extraction as? LinkPreviewExtraction.Success)?.result)
    }

    private fun createResponse(
        url: String,
        result: LinkPreviewResult?,
    ): CreateLinkPreviewResponse {
        if (result == null) return CreateLinkPreviewResponse(url = url)

        val thumbnailUrl =
            result.thumbnailKey
                ?.let(urlResolver::previewUrl)
        val faviconUrl =
            if (thumbnailUrl == null) {
                result.faviconKey
                    ?.let(urlResolver::faviconUrl)
            } else {
                null
            }

        return CreateLinkPreviewResponse(
            url = url,
            title =
                result.title
                    ?.trim()
                    ?.takeIf(String::isNotEmpty)
                    ?.take(300),
            thumbnailUrl = thumbnailUrl,
            faviconUrl = faviconUrl,
            isVideo = result.isVideo,
        )
    }

    private fun isAbsoluteHttpUrl(value: String): Boolean =
        runCatching { URI(value) }.getOrNull()?.let {
            it.isAbsolute && it.host != null && it.userInfo == null &&
                (
                    it.scheme
                        .equals("http", ignoreCase = true) ||
                        it.scheme
                            .equals("https", ignoreCase = true)
                )
        } ?: false
}
