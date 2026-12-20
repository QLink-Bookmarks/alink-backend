package com.arcalinki.folder.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.scroll.Base64CursorCodec
import com.arcalinki.common.scroll.DEFAULT_SCROLL_SIZE
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.common.scroll.ScrollResponse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.domain.FolderOrderKey
import com.arcalinki.folder.domain.FolderSort
import com.arcalinki.folder.dto.FolderSearchCursor
import com.arcalinki.folder.dto.FolderSearchCursorValue
import com.arcalinki.folder.dto.GetFoldersContentResponse
import com.arcalinki.folder.dto.SearchFoldersQuery
import com.arcalinki.folder.dto.toFoldersContentResponse
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.user.repository.UserRepository

class GetFoldersService(
    private val tx: TransactionRunner,
    private val folderRepository: FolderRepository,
    private val userRepository: UserRepository,
) {
    suspend fun getFolders(
        loginId: Long,
        query: String?,
        orderKey: String? = null,
        order: String? = null,
        scrollRequest: ScrollRequest,
        isOwner: Boolean? = null,
    ): ScrollResponse<GetFoldersContentResponse> =
        tx.readOnly {
            userRepository
                .emptyById(loginId)
                .requireFalse(ErrorCode.FOLDER_OWNER_NOT_FOUND)

            val sort = FolderSort.of(orderKey = orderKey, order = order)
            val cursor =
                scrollRequest.cursor
                    ?.let { decodeCursor(encoded = it, sort = sort) }
            val size =
                scrollRequest.size
                    .takeIf { it > 0 } ?: DEFAULT_SCROLL_SIZE
            val queries =
                folderRepository.search(
                    ownerId = loginId,
                    query = query,
                    sort = sort,
                    cursor = cursor,
                    size = size,
                    isOwner = isOwner,
                )
            val hasNext = queries.size > size
            val contents = queries.take(size)

            ScrollResponse(
                isEmpty = contents.isEmpty(),
                contents = contents.map { it.toFoldersContentResponse() },
                nextCursor =
                    contents
                        .lastOrNull()
                        ?.takeIf { hasNext }
                        ?.let { encodeCursor(query = it, sort = sort) },
                hasNext = hasNext,
            )
        }

    private suspend fun decodeCursor(
        encoded: String,
        sort: FolderSort,
    ): FolderSearchCursor {
        val cursor = Base64CursorCodec.decode<FolderSearchCursor>(encoded)
        sort.validateCursor(orderKey = cursor.orderKey, direction = cursor.direction, order = cursor.order)
        validateCursorValue(value = cursor.value, orderKey = sort.orderKey)

        return cursor.withCreatedAt(sort.orderKey)
    }

    private fun validateCursorValue(
        value: FolderSearchCursorValue,
        orderKey: FolderOrderKey,
    ) {
        when (orderKey) {
            FolderOrderKey.CREATED_AT -> {
                value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            }

            FolderOrderKey.NAME -> {
                value.name ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
                value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            }

            FolderOrderKey.SIMILARITY -> {
                value.score ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
                value.id ?: throw BusinessException(ErrorCode.COMMON_CURSOR_FIELD_MISSING)
            }
        }
    }

    private suspend fun FolderSearchCursor.withCreatedAt(orderKey: FolderOrderKey): FolderSearchCursor =
        when {
            orderKey != FolderOrderKey.CREATED_AT || value.createdAt != null -> {
                this
            }

            else -> {
                folderRepository
                    .findCreatedAtById(value.id!!)
                    ?.let { copy(value = value.copy(createdAt = it)) }
                    ?: throw BusinessException(ErrorCode.COMMON_CURSOR_MALFORMED)
            }
        }

    private fun encodeCursor(
        query: SearchFoldersQuery,
        sort: FolderSort,
    ): String =
        Base64CursorCodec.encode(
            FolderSearchCursor(
                orderKey = sort.orderKey,
                direction = sort.direction,
                value =
                    FolderSearchCursorValue(
                        id = query.id,
                        createdAt = query.createdAt,
                        name = query.name,
                        score = query.score,
                    ),
            ),
        )
}
