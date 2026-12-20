package com.akalinki.support

import com.akalinki.common.scroll.ScrollRequest
import com.akalinki.link.domain.Link
import com.akalinki.link.dto.PublicFolderLinkResponse
import com.akalinki.link.service.GetLinksService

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
