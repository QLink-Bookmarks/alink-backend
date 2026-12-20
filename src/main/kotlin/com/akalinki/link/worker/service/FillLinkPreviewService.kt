package com.akalinki.link.worker.service

import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.image.service.PreviewImageUrlResolver
import com.akalinki.link.client.LinkPreviewCaller
import com.akalinki.link.client.LinkPreviewExtraction
import com.akalinki.link.client.LinkPreviewMode
import com.akalinki.link.client.LinkPreviewSyncClient
import com.akalinki.link.repository.LinkRepository

class FillLinkPreviewService(
    private val tx: TransactionRunner,
    private val linkRepository: LinkRepository,
    private val previewClient: LinkPreviewSyncClient,
    private val urlResolver: PreviewImageUrlResolver,
) {
    suspend fun fill(linkId: Long) {
        val link = tx.readOnly { linkRepository.findById(linkId) } ?: return
        if (link.hasPreview) return

        val extraction =
            previewClient.extract(
                url = link.url,
                mode = LinkPreviewMode.PREVIEW,
                caller = LinkPreviewCaller.LINK_FILL,
            )
        val preview = (extraction as? LinkPreviewExtraction.Success)?.result ?: return
        val thumbnailUrl =
            preview.thumbnailKey
                ?.let(urlResolver::previewUrl)
        val faviconUrl =
            preview.faviconKey
                ?.takeIf { thumbnailUrl == null }
                ?.let(urlResolver::faviconUrl)
        if (thumbnailUrl == null && faviconUrl == null) return

        tx.required {
            linkRepository.updatePreview(
                link.fillPreview(
                    thumbnailUrl = thumbnailUrl,
                    faviconUrl = faviconUrl,
                    isVideo = preview.isVideo,
                ),
            )
        }
    }
}
