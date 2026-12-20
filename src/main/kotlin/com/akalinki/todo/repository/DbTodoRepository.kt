package com.akalinki.todo.repository

import com.akalinki.common.database.likeQuery
import com.akalinki.common.database.longLiteral
import com.akalinki.common.database.lowerText
import com.akalinki.common.search.SortDirection
import com.akalinki.link.repository.table.Links
import com.akalinki.todo.domain.Todo
import com.akalinki.todo.domain.TodoOrderKey
import com.akalinki.todo.domain.TodoSort
import com.akalinki.todo.domain.TodoStatus
import com.akalinki.todo.dto.LinkDetailTodoQuery
import com.akalinki.todo.dto.SearchTodosQuery
import com.akalinki.todo.dto.TodoReminderFilter
import com.akalinki.todo.dto.TodoSearchCursor
import com.akalinki.todo.dto.TodoSearchCursorValue
import com.akalinki.todo.dto.toLinkDetailTodoQuery
import com.akalinki.todo.dto.toSearchTodosQuery
import com.akalinki.todo.repository.table.Todos
import com.akalinki.todo.repository.table.fromDomain
import com.akalinki.todo.repository.table.refreshUpdatedAt
import com.akalinki.todo.repository.table.toTodoDomain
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

class DbTodoRepository : TodoRepository {
    override suspend fun insert(todo: Todo): Todo =
        Todos
            .insertReturning { it.fromDomain(todo) }
            .single()
            .toTodoDomain()

    override suspend fun findById(todoId: Long): Todo? =
        Todos
            .selectAll()
            .where { Todos.id eq todoId }
            .singleOrNull()
            ?.toTodoDomain()

    override suspend fun findByIdForShare(todoId: Long): Todo? =
        Todos
            .selectAll()
            .where { Todos.id eq todoId }
            .forUpdate(ForUpdateOption.PostgreSQL.ForShare)
            .singleOrNull()
            ?.toTodoDomain()

    override suspend fun findAllByLinkIdsForUpdate(linkIds: List<Long>): List<Todo> =
        Todos
            .selectAll()
            .where {
                Todos.linkId inList
                    linkIds
                        .distinct()
                        .sorted()
            }.orderBy(Todos.id to SortOrder.ASC)
            .forUpdate()
            .map { it.toTodoDomain() }

    override suspend fun findAllByIds(todoIds: List<Long>): List<Todo> {
        if (todoIds.isEmpty()) {
            return emptyList()
        }

        return Todos
            .selectAll()
            .where { Todos.id inList todoIds }
            .map { it.toTodoDomain() }
    }

    override suspend fun findAllByLinkId(linkId: Long): List<Todo> =
        Todos
            .selectAll()
            .where { Todos.linkId eq linkId }
            .orderBy(Todos.id to SortOrder.ASC)
            .map { it.toTodoDomain() }

    override suspend fun findAllWithReminderBetween(
        startInclusive: Instant,
        endExclusive: Instant,
    ): List<Todo> =
        Todos
            .selectAll()
            .where {
                (Todos.reminderAt greaterEq startInclusive.toJavaInstant()) and
                    (Todos.reminderAt less endExclusive.toJavaInstant()) and
                    Todos.completedAt
                        .isNull()
            }.orderBy(Todos.reminderAt to SortOrder.ASC)
            .map { it.toTodoDomain() }

    override suspend fun findAllByLinkIdForLinkDetail(linkId: Long): List<LinkDetailTodoQuery> =
        Todos
            .select(
                Todos.id,
                Todos.title,
                Todos.completedAt,
                Todos.reminderAt,
                Todos.repeatUntil,
                Todos.repeatDays,
                Todos.repeatTime,
                Todos.repeatTimezone,
            ).where { Todos.linkId eq linkId }
            .orderBy(Todos.id to SortOrder.ASC)
            .map { it.toLinkDetailTodoQuery() }

    override suspend fun findAllByLinkIds(linkIds: List<Long>): List<Todo> {
        if (linkIds.isEmpty()) {
            return emptyList()
        }

        return Todos
            .selectAll()
            .where { Todos.linkId inList linkIds }
            .map { it.toTodoDomain() }
    }

    override suspend fun findAllByOwnerId(ownerId: Long): List<Todo> =
        Todos
            .selectAll()
            .where { Todos.ownerId eq ownerId }
            .map { it.toTodoDomain() }

    override suspend fun countDue(
        ownerId: Long,
        now: Instant,
    ): Int =
        Todos
            .selectAll()
            .where { (Todos.ownerId eq ownerId) and dueAt(now) }
            .count()
            .toInt()

    override suspend fun search(
        ownerId: Long,
        query: String?,
        sort: TodoSort,
        cursor: TodoSearchCursor?,
        size: Int,
        status: TodoStatus?,
        isCompleted: Boolean?,
        reminderAt: TodoReminderFilter?,
        now: Instant,
    ): List<SearchTodosQuery> {
        val joined =
            Todos.join(
                otherTable = Links,
                joinType = JoinType.INNER,
                additionalConstraint = { Todos.linkId eq Links.id },
            )
        val linkTitle =
            Links.title
                .alias("link_title")
        val nowValue = now.toJavaInstant()

        return joined
            .select(
                Todos.id,
                Todos.title,
                Todos.completedAt,
                Todos.reminderAt,
                Todos.repeatUntil,
                Todos.repeatDays,
                Todos.repeatTime,
                Todos.createdAt,
                Todos.linkId,
                Links.url,
                linkTitle,
                Links.thumbnailUrl,
                Links.faviconUrl,
            ).where { Todos.ownerId eq ownerId }
            .apply {
                query?.let { keyword ->
                    andWhere { lowerText(Todos.title) like lowerText(likeQuery(keyword)) }
                }
                status?.let { filter ->
                    andWhere { filter.condition(nowValue) }
                }
                isCompleted?.let { completed ->
                    andWhere {
                        if (completed) {
                            Todos.completedAt
                                .isNotNull()
                        } else {
                            Todos.completedAt
                                .isNull()
                        }
                    }
                }
                reminderAt?.let { filter ->
                    andWhere {
                        when (filter) {
                            TodoReminderFilter.OVERDUE -> {
                                (Todos.reminderAt less nowValue) and
                                    Todos.completedAt
                                        .isNull()
                            }

                            TodoReminderFilter.UPCOMING -> {
                                (Todos.reminderAt greaterEq nowValue) and
                                    Todos.completedAt
                                        .isNull()
                            }

                            TodoReminderFilter.DUE -> {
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
            .map { it.toSearchTodosQuery(linkTitle) }
    }

    private fun dueAt(now: Instant): Op<Boolean> =
        (Todos.reminderAt less (now + Todo.DUE_SOON_WINDOW).toJavaInstant()) and
            Todos.completedAt
                .isNull()

    override suspend fun update(todo: Todo): Todo =
        Todos
            .updateReturning(where = { Todos.id eq todo.id!! }) {
                it.fromDomain(todo)
                it.refreshUpdatedAt()
            }.single()
            .toTodoDomain()

    override suspend fun deleteById(todoId: Long) {
        Todos.deleteWhere { id eq todoId }
    }

    private fun TodoStatus.condition(now: java.time.Instant): Op<Boolean> =
        when (this) {
            TodoStatus.COMPLETED -> {
                Todos.completedAt
                    .isNotNull()
            }

            TodoStatus.OVERDUE -> {
                Todos.completedAt
                    .isNull() and (Todos.reminderAt less now)
            }

            TodoStatus.ACTIVE -> {
                Todos.completedAt
                    .isNull() and
                    (
                        Todos.reminderAt
                            .isNull() or (Todos.reminderAt greaterEq now)
                    )
            }
        }

    private fun cursorFilter(
        sort: TodoSort,
        cursorValue: TodoSearchCursorValue,
        cursorId: Long,
    ): Op<Boolean> {
        val idBeyond = beyond(expression = Todos.id, cursorValue = longLiteral(cursorId), direction = sort.direction)

        return when (sort.orderKey) {
            TodoOrderKey.REMINDER_AT -> {
                keysetAfter(
                    column = Todos.reminderAt,
                    value = cursorValue.reminderAt,
                    idBeyond = idBeyond,
                    direction = sort.direction,
                )
            }

            TodoOrderKey.CREATED_AT -> {
                idBeyond
            }

            TodoOrderKey.COMPLETED_AT -> {
                keysetAfter(
                    column = Todos.completedAt,
                    value = cursorValue.completedAt,
                    idBeyond = idBeyond,
                    direction = sort.direction,
                )
            }
        }
    }

    private fun orderBy(sort: TodoSort): Array<Pair<Expression<*>, SortOrder>> {
        val sortOrder =
            sort.direction
                .sortOrder()

        return when (sort.orderKey) {
            TodoOrderKey.REMINDER_AT -> arrayOf(Todos.reminderAt to sortOrder, Todos.id to sortOrder)
            TodoOrderKey.CREATED_AT -> arrayOf(Todos.id to sortOrder)
            TodoOrderKey.COMPLETED_AT -> arrayOf(Todos.completedAt to sortOrder, Todos.id to sortOrder)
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
