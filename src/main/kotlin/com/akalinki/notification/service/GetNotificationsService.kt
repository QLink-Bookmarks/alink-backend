package com.akalinki.notification.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireFalse
import com.akalinki.common.scroll.Base64CursorCodec
import com.akalinki.common.scroll.ScrollRequest
import com.akalinki.common.scroll.ScrollResponse
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.notification.domain.NotificationContext
import com.akalinki.notification.domain.NotificationOrderKey
import com.akalinki.notification.domain.NotificationSort
import com.akalinki.notification.dto.DEFAULT_NOTIFICATION_SCROLL_SIZE
import com.akalinki.notification.dto.GetNotificationsContentResponse
import com.akalinki.notification.dto.NotificationSearchCursor
import com.akalinki.notification.dto.NotificationSearchCursorValue
import com.akalinki.notification.dto.SearchNotificationsQuery
import com.akalinki.notification.repository.NotificationRepository
import com.akalinki.user.repository.UserRepository

class GetNotificationsService(
    private val tx: TransactionRunner,
    private val notificationRepository: NotificationRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getNotifications(
        loginId: Long,
        query: String?,
        type: String? = null,
        orderKey: String? = null,
        order: String? = null,
        scrollRequest: ScrollRequest,
    ): ScrollResponse<GetNotificationsContentResponse> =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.USER_NOT_FOUND)

            val typeFilter =
                type?.let {
                    NotificationContext.from(it)
                        ?: throw BusinessException(ErrorCode.COMMON_INVALID_FILTER)
                }
            val sort = NotificationSort.of(orderKey = orderKey, order = order)
            val cursor =
                scrollRequest.cursor
                    ?.let { decodeCursor(encoded = it, sort = sort) }
            val size =
                scrollRequest.size
                    .takeIf { it > 0 } ?: DEFAULT_NOTIFICATION_SCROLL_SIZE
            val queries =
                notificationRepository.search(
                    userId = loginId,
                    query = query,
                    type = typeFilter,
                    sort = sort,
                    cursor = cursor,
                    size = size,
                )
            val hasNext = queries.size > size
            val contents = queries.take(size)

            ScrollResponse(
                isEmpty = contents.isEmpty(),
                contents = contents.map { it.toResponse() },
                nextCursor =
                    contents
                        .lastOrNull()
                        ?.takeIf {
                            hasNext
                        }?.let { encodeCursor(query = it, type = typeFilter, sort = sort) },
                hasNext = hasNext,
            )
        }

    private fun decodeCursor(
        encoded: String,
        sort: NotificationSort,
    ): NotificationSearchCursor {
        val cursor = Base64CursorCodec.decode<NotificationSearchCursor>(encoded)
        sort.validateCursor(orderKey = cursor.orderKey, direction = cursor.direction, order = cursor.order)
        cursor.value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)

        if (sort.orderKey == NotificationOrderKey.FIRED_AT) {
            cursor.value.firedAt ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
        }

        return cursor
    }

    private fun encodeCursor(
        query: SearchNotificationsQuery,
        type: NotificationContext?,
        sort: NotificationSort,
    ): String =
        Base64CursorCodec.encode(
            NotificationSearchCursor(
                orderKey = sort.orderKey,
                direction = sort.direction,
                value =
                    NotificationSearchCursorValue(
                        id = query.id,
                        type = type,
                        firedAt = query.firedAt,
                    ),
            ),
        )

    private fun SearchNotificationsQuery.toResponse(): GetNotificationsContentResponse =
        GetNotificationsContentResponse(
            id = id,
            title = title,
            message = message,
            firedAt = firedAt,
            readAt = readAt,
            context = context,
            contextId = contextId,
        )
}
