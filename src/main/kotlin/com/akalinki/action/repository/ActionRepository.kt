package com.akalinki.action.repository

import com.akalinki.action.domain.Action
import com.akalinki.action.domain.ActionSort
import com.akalinki.action.domain.ActionStatus
import com.akalinki.action.dto.ActionReminderFilter
import com.akalinki.action.dto.ActionSearchCursor
import com.akalinki.action.dto.LinkDetailActionQuery
import com.akalinki.action.dto.SearchActionsQuery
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
