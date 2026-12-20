package com.arcalinki.support

import com.arcalinki.action.service.GetActionsService
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.link.service.GetLinkDetailService
import com.arcalinki.link.service.GetLinksService
import io.kotest.matchers.nulls.shouldNotBeNull

suspend fun GetLinkDetailService.getMemberLinkDetail(
    loginId: Long,
    linkId: Long,
) = getMemberLinkDetailOrNull(viewerId = loginId, linkId = linkId).shouldNotBeNull()

suspend fun GetLinksService.getMemberLinks(
    loginId: Long,
    query: String?,
    folderId: Long?,
    isFavorite: Boolean? = null,
    orderKey: String? = null,
    order: String? = null,
    scrollRequest: ScrollRequest,
) = getMemberLinksOrNull(
    viewerId = loginId,
    query = query,
    folderId = folderId,
    isFavorite = isFavorite,
    orderKey = orderKey,
    order = order,
    scrollRequest = scrollRequest,
).shouldNotBeNull()

suspend fun GetActionsService.getMemberActions(
    loginId: Long,
    status: String? = null,
    orderKey: String? = null,
    order: String? = null,
    scrollRequest: ScrollRequest,
    isCompleted: Boolean?,
    reminderAt: String?,
) = getActions(
    loginId = loginId,
    status = status,
    orderKey = orderKey,
    order = order,
    scrollRequest = scrollRequest,
    isCompleted = isCompleted,
    reminderAt = reminderAt,
)
