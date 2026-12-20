package com.arcalinki.action.repository

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.ActionSort
import com.arcalinki.action.domain.ActionStatus
import com.arcalinki.action.dto.ActionReminderFilter
import com.arcalinki.action.dto.ActionSearchCursor
import com.arcalinki.action.dto.LinkDetailActionQuery
import com.arcalinki.action.dto.SearchActionsQuery
import kotlin.time.Instant

interface ActionRepository {
    suspend fun insert(action: Action): Action

    suspend fun findById(actionId: Long): Action?

    suspend fun findByIdForShare(actionId: Long): Action?

    suspend fun findAllByLinkIdsForUpdate(linkIds: List<Long>): List<Action>

    suspend fun findAllByIds(actionIds: List<Long>): List<Action>

    suspend fun findAllByLinkId(linkId: Long): List<Action>

    suspend fun findAllWithReminderBetween(
        startInclusive: Instant,
        endExclusive: Instant,
    ): List<Action>

    suspend fun findAllByLinkIdForLinkDetail(linkId: Long): List<LinkDetailActionQuery>

    suspend fun findAllByLinkIds(linkIds: List<Long>): List<Action>

    suspend fun findAllByOwnerId(ownerId: Long): List<Action>

    suspend fun countDue(
        ownerId: Long,
        now: Instant,
    ): Int

    suspend fun search(
        ownerId: Long,
        query: String?,
        sort: ActionSort,
        cursor: ActionSearchCursor?,
        size: Int,
        status: ActionStatus?,
        isCompleted: Boolean?,
        reminderAt: ActionReminderFilter?,
        now: Instant,
    ): List<SearchActionsQuery>

    suspend fun update(action: Action): Action

    suspend fun deleteById(actionId: Long)
}
