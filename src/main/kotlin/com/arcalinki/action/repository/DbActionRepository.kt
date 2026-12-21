package com.arcalinki.action.repository

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.ActionOrderKey
import com.arcalinki.action.domain.ActionSort
import com.arcalinki.action.domain.ActionStatus
import com.arcalinki.action.dto.ActionReminderFilter
import com.arcalinki.action.dto.ActionSearchCursor
import com.arcalinki.action.dto.ActionSearchCursorValue
import com.arcalinki.action.dto.LinkDetailActionQuery
import com.arcalinki.action.dto.SearchActionsQuery
import com.arcalinki.action.dto.toLinkDetailActionQuery
import com.arcalinki.action.dto.toSearchActionsQuery
import com.arcalinki.action.repository.table.Actions
import com.arcalinki.action.repository.table.fromDomain
import com.arcalinki.action.repository.table.refreshUpdatedAt
import com.arcalinki.action.repository.table.toActionDomain
import com.arcalinki.common.database.likeQuery
import com.arcalinki.common.database.longLiteral
import com.arcalinki.common.database.lowerText
import com.arcalinki.common.search.SortDirection
import com.arcalinki.link.repository.table.Links
import org.jetbrains.exposed.v1.core.EqOp
import org.jetbrains.exposed.v1.core.Expression
import org.jetbrains.exposed.v1.core.GreaterOp
import org.jetbrains.exposed.v1.core.IsNullOp
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.LessOp
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.QueryParameter
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.alias
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.javatime.JavaInstantColumnType
import org.jetbrains.exposed.v1.jdbc.andWhere
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.updateReturning
import kotlin.time.Instant
import kotlin.time.toJavaInstant

class DbActionRepository : ActionRepository {
    override suspend fun insert(action: Action): Action =
        Actions
            .insertReturning { it.fromDomain(action) }
            .single()
            .toActionDomain()

    override suspend fun findById(actionId: Long): Action? =
        Actions
            .selectAll()
            .where { Actions.id eq actionId }
            .singleOrNull()
            ?.toActionDomain()

    override suspend fun findByIdForShare(actionId: Long): Action? =
        Actions
            .selectAll()
            .where { Actions.id eq actionId }
            .forUpdate(ForUpdateOption.PostgreSQL.ForShare)
            .singleOrNull()
            ?.toActionDomain()

    override suspend fun findAllByLinkIdsForUpdate(linkIds: List<Long>): List<Action> =
        Actions
            .selectAll()
            .where {
                Actions.linkId inList
                    linkIds
                        .distinct()
                        .sorted()
            }.orderBy(Actions.id to SortOrder.ASC)
            .forUpdate()
            .map { it.toActionDomain() }

    override suspend fun findAllByIds(actionIds: List<Long>): List<Action> {
        if (actionIds.isEmpty()) {
            return emptyList()
        }

        return Actions
            .selectAll()
            .where { Actions.id inList actionIds }
            .map { it.toActionDomain() }
    }

    override suspend fun findAllByLinkId(linkId: Long): List<Action> =
        Actions
            .selectAll()
            .where { Actions.linkId eq linkId }
            .orderBy(Actions.id to SortOrder.ASC)
            .map { it.toActionDomain() }

    override suspend fun findAllWithReminderBetween(
        startInclusive: Instant,
        endExclusive: Instant,
    ): List<Action> =
        Actions
            .selectAll()
            .where {
                (Actions.reminderAt greaterEq startInclusive.toJavaInstant()) and
                    (Actions.reminderAt less endExclusive.toJavaInstant()) and
                    Actions.completedAt
                        .isNull()
            }.orderBy(Actions.reminderAt to SortOrder.ASC)
            .map { it.toActionDomain() }

    override suspend fun findAllByLinkIdForLinkDetail(linkId: Long): List<LinkDetailActionQuery> =
        Actions
            .select(
                Actions.id,
                Actions.title,
                Actions.completedAt,
                Actions.reminderAt,
                Actions.repeatUntil,
                Actions.repeatDays,
                Actions.repeatTime,
                Actions.repeatTimezone,
            ).where { Actions.linkId eq linkId }
            .orderBy(Actions.id to SortOrder.ASC)
            .map { it.toLinkDetailActionQuery() }

    override suspend fun findAllByLinkIds(linkIds: List<Long>): List<Action> {
        if (linkIds.isEmpty()) {
            return emptyList()
        }

        return Actions
            .selectAll()
            .where { Actions.linkId inList linkIds }
            .map { it.toActionDomain() }
    }

    override suspend fun findAllByOwnerId(ownerId: Long): List<Action> =
        Actions
            .selectAll()
            .where { Actions.ownerId eq ownerId }
            .map { it.toActionDomain() }

    override suspend fun countDue(
        ownerId: Long,
        now: Instant,
    ): Int =
        Actions
            .selectAll()
            .where { (Actions.ownerId eq ownerId) and dueAt(now) }
            .count()
            .toInt()

    override suspend fun search(
        ownerId: Long,
        query: String?,
        sort: ActionSort,
        cursor: ActionSearchCursor?,
        size: Int,
        status: ActionStatus?,
        isCompleted: Boolean?,
        reminderAt: ActionReminderFilter?,
        now: Instant,
    ): List<SearchActionsQuery> {
        val joined =
            Actions.join(
                otherTable = Links,
                joinType = JoinType.INNER,
                additionalConstraint = { Actions.linkId eq Links.id },
            )
        val linkTitle =
            Links.title
                .alias("link_title")
        val nowValue = now.toJavaInstant()

        return joined
            .select(
                Actions.id,
                Actions.title,
                Actions.completedAt,
                Actions.reminderAt,
                Actions.repeatUntil,
                Actions.repeatDays,
                Actions.repeatTime,
                Actions.createdAt,
                Actions.linkId,
                Links.url,
                linkTitle,
                Links.thumbnailUrl,
                Links.faviconUrl,
            ).where { Actions.ownerId eq ownerId }
            .apply {
                query?.let { keyword ->
                    andWhere { lowerText(Actions.title) like lowerText(likeQuery(keyword)) }
                }
                status?.let { filter ->
                    andWhere { filter.condition(nowValue) }
                }
                isCompleted?.let { completed ->
                    andWhere {
                        if (completed) {
                            Actions.completedAt
                                .isNotNull()
                        } else {
                            Actions.completedAt
                                .isNull()
                        }
                    }
                }
                reminderAt?.let { filter ->
                    andWhere {
                        when (filter) {
                            ActionReminderFilter.OVERDUE -> {
                                (Actions.reminderAt less nowValue) and
                                    Actions.completedAt
                                        .isNull()
                            }

                            ActionReminderFilter.UPCOMING -> {
                                (Actions.reminderAt greaterEq nowValue) and
                                    Actions.completedAt
                                        .isNull()
                            }

                            ActionReminderFilter.DUE -> {
                                dueAt(now)
                            }
                        }
                    }
                }
                cursor?.value?.let { cursorValue ->
                    cursorValue.id?.let { cursorId ->
                        andWhere { cursorFilter(sort = sort, cursorValue = cursorValue, cursorId = cursorId) }
                    }
                }
            }.orderBy(*orderBy(sort))
            .limit(size + 1)
            .map { it.toSearchActionsQuery(linkTitle) }
    }

    private fun dueAt(now: Instant): Op<Boolean> =
        (Actions.reminderAt less (now + Action.DUE_SOON_WINDOW).toJavaInstant()) and
            Actions.completedAt
                .isNull()

    override suspend fun update(action: Action): Action =
        Actions
            .updateReturning(where = { Actions.id eq action.id!! }) {
                it.fromDomain(action)
                it.refreshUpdatedAt()
            }.single()
            .toActionDomain()

    override suspend fun deleteById(actionId: Long) {
        Actions.deleteWhere { id eq actionId }
    }

    private fun ActionStatus.condition(now: java.time.Instant): Op<Boolean> =
        when (this) {
            ActionStatus.COMPLETED -> {
                Actions.completedAt
                    .isNotNull()
            }

            ActionStatus.OVERDUE -> {
                Actions.completedAt
                    .isNull() and (Actions.reminderAt less now)
            }

            ActionStatus.ACTIVE -> {
                Actions.completedAt
                    .isNull() and
                    (
                        Actions.reminderAt
                            .isNull() or (Actions.reminderAt greaterEq now)
                    )
            }
        }

    private fun cursorFilter(
        sort: ActionSort,
        cursorValue: ActionSearchCursorValue,
        cursorId: Long,
    ): Op<Boolean> {
        val idBeyond = beyond(expression = Actions.id, cursorValue = longLiteral(cursorId), direction = sort.direction)

        return when (sort.orderKey) {
            ActionOrderKey.REMINDER_AT -> {
                keysetAfter(
                    column = Actions.reminderAt,
                    value = cursorValue.reminderAt,
                    idBeyond = idBeyond,
                    direction = sort.direction,
                )
            }

            ActionOrderKey.CREATED_AT -> {
                idBeyond
            }

            ActionOrderKey.COMPLETED_AT -> {
                keysetAfter(
                    column = Actions.completedAt,
                    value = cursorValue.completedAt,
                    idBeyond = idBeyond,
                    direction = sort.direction,
                )
            }
        }
    }

    private fun orderBy(sort: ActionSort): Array<Pair<Expression<*>, SortOrder>> {
        val sortOrder =
            sort.direction
                .sortOrder()

        return when (sort.orderKey) {
            ActionOrderKey.REMINDER_AT -> arrayOf(Actions.reminderAt to sortOrder, Actions.id to sortOrder)
            ActionOrderKey.CREATED_AT -> arrayOf(Actions.id to sortOrder)
            ActionOrderKey.COMPLETED_AT -> arrayOf(Actions.completedAt to sortOrder, Actions.id to sortOrder)
        }
    }

    private fun SortDirection.sortOrder(): SortOrder =
        when (this) {
            SortDirection.ASC -> SortOrder.ASC_NULLS_LAST
            SortDirection.DESC -> SortOrder.DESC_NULLS_LAST
        }

    private fun keysetAfter(
        column: Expression<*>,
        value: Instant?,
        idBeyond: Op<Boolean>,
        direction: SortDirection,
    ): Op<Boolean> {
        if (value == null) {
            return IsNullOp(column) and idBeyond
        }

        val cursorValue = QueryParameter(value.toJavaInstant(), JavaInstantColumnType())

        return beyond(expression = column, cursorValue = cursorValue, direction = direction) or
            (EqOp(column, cursorValue) and idBeyond) or
            IsNullOp(column)
    }

    private fun beyond(
        expression: Expression<*>,
        cursorValue: Expression<*>,
        direction: SortDirection,
    ): Op<Boolean> =
        when (direction) {
            SortDirection.ASC -> GreaterOp(expression, cursorValue)
            SortDirection.DESC -> LessOp(expression, cursorValue)
        }
}
