package com.arcalinki.action.repository.table

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.link.repository.table.Links
import com.arcalinki.user.repository.table.Users
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.VarCharColumnType
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.time
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object Actions : Table("todos") {
    val id = long("id").autoIncrement()
    val linkId = reference("link_id", Links.id, onDelete = ReferenceOption.CASCADE)
    val ownerId = reference("owner_id", Users.id, onDelete = ReferenceOption.CASCADE)
    val title = varchar("title", 50)
    val reminderAt = timestamp("reminder_at").nullable()
    val repeatUntil = timestamp("repeat_until").nullable()
    val repeatDays = array("repeat_days", VarCharColumnType(3)).nullable()
    val repeatTime = time("repeat_time").nullable()
    val repeatTimezone = varchar("repeat_timezone", 100).nullable()
    val completedAt = timestamp("completed_at").nullable()
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        index("todos_link_id_idx", false, linkId)
        index("todos_owner_id_idx", false, ownerId)
    }
}

fun ResultRow.toActionDomain(): Action =
    Action(
        id = this[Actions.id],
        linkId = this[Actions.linkId],
        ownerId = this[Actions.ownerId],
        title = this[Actions.title],
        reminderAt = this[Actions.reminderAt]?.toKotlinInstant(),
        repeatUntil = this[Actions.repeatUntil]?.toKotlinInstant(),
        repeatDays = this[Actions.repeatDays]?.map { RepeatDay.valueOf(it) },
        repeatTime = this[Actions.repeatTime],
        repeatTimezone = this[Actions.repeatTimezone]?.let(java.time.ZoneId::of),
        completedAt = this[Actions.completedAt]?.toKotlinInstant(),
        createdAt = this[Actions.createdAt].toKotlinInstant(),
        updatedAt = this[Actions.updatedAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromDomain(action: Action) {
    this[Actions.linkId] = action.linkId
    this[Actions.ownerId] = action.ownerId
    this[Actions.title] = action.title
    this[Actions.reminderAt] =
        action.reminderAt
            ?.toJavaInstant()
    this[Actions.repeatUntil] =
        action.repeatUntil
            ?.toJavaInstant()
    this[Actions.repeatDays] =
        action.repeatDays
            ?.map { it.name }
    this[Actions.repeatTime] = action.repeatTime
    this[Actions.repeatTimezone] =
        action.repeatTimezone
            ?.id
    this[Actions.completedAt] =
        action.completedAt
            ?.toJavaInstant()
}

fun UpdateBuilder<*>.refreshUpdatedAt() {
    this[Actions.updatedAt] =
        java.time.Instant
            .now()
}
