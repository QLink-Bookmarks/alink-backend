package com.arcalinki.support

import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.link.domain.Link
import com.arcalinki.link.dto.PublicFolderLinkResponse
import com.arcalinki.link.service.GetLinksService

suspend fun GetLinksService.getPublicLinks(
    folderId: Long,
    orderKey: String?,
    order: String?,
    scroll: ScrollRequest,
) = getPublicLinks(
    query = null,
    folderId = folderId,
    isFavorite = null,
    orderKey = orderKey,
    order = order,
    scrollRequest = scroll,
)

fun Link.toPublicListItem() =
    PublicFolderLinkResponse(
        id = id!!,
        title = title,
        url = url,
        thumbnailUrl = thumbnailUrl,
        faviconUrl = faviconUrl,
        isVideo = isVideo,
        contentExcerpt = null,
    )
