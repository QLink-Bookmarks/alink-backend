package com.akalinki.link.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.image.service.PreviewImageUrlResolver
import com.akalinki.link.client.LinkPreviewCaller
import com.akalinki.link.client.LinkPreviewExtraction
import com.akalinki.link.client.LinkPreviewMode
import com.akalinki.link.client.LinkPreviewResult
import com.akalinki.link.client.LinkPreviewSyncClient
import com.akalinki.link.dto.CreateLinkPreviewResponse
import com.akalinki.user.repository.UserRepository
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
