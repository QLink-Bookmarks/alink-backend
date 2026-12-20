package com.akalinki.support.fixture

import com.akalinki.todo.domain.RepeatDay
import com.akalinki.todo.domain.Todo
import com.akalinki.todo.dto.CompleteTodoRequest
import com.akalinki.todo.dto.LinkTodoToCreateRequest
import com.akalinki.todo.dto.LinkTodoToUpdateRequest
import com.akalinki.todo.dto.UpdateTodoRequest
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

object TodoFixture {
    fun createRandomTodoOf(
        linkId: Long,
        ownerId: Long,
        title: String = RandomFixture.randomSentenceWithMax(50),
        reminderAt: Instant? =
            RandomFixture
                .randomDateTime()
                .toInstant()
                .toKotlinInstant(),
        repeatUntil: Instant? = null,
        repeatDays: List<RepeatDay>? = null,
        repeatTime: LocalTime? = null,
        repeatTimezone: ZoneId? = null,
        completedAt: Instant? = null,
    ): Todo =
        Todo(
            id = RandomFixture.randomId(),
            linkId = linkId,
            ownerId = ownerId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
            completedAt = completedAt,
        )

    fun createRescheduledTodoOf(
        todo: Todo,
        reminderAt: Instant,
    ): Todo =
        todo.update(
            linkId = todo.linkId,
            title = todo.title,
            reminderAt = reminderAt,
            repeatUntil = todo.repeatUntil,
            repeatDays = todo.repeatDays,
            repeatTime =
                todo.repeatTime
                    ?.toString(),
            repeatTimezone =
                todo.repeatTimezone
                    ?.id,
            now =
                Clock.System
                    .now(),
        )

    fun createRepeatingTodoOf(
        linkId: Long,
        ownerId: Long,
        reminderAt: Instant? = RandomFixture.randomPastInstant(),
        repeatUntil: Instant =
            Clock.System
                .now() + 14.days,
        repeatDays: List<RepeatDay> =
            listOf(RepeatDay.entries[RandomFixture.randomInt(0, RepeatDay.entries.lastIndex)]),
        repeatTime: LocalTime =
            RandomFixture
                .randomTime()
                .truncatedTo(ChronoUnit.MINUTES),
        repeatTimezone: ZoneId = ZoneId.of("Asia/Seoul"),
    ): Todo =
        createRandomTodoOf(
            linkId = linkId,
            ownerId = ownerId,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
        )

    fun createOverdueCompletedTodoOf(
        linkId: Long,
        ownerId: Long,
    ): Todo =
        createRandomTodoOf(
            linkId = linkId,
            ownerId = ownerId,
            reminderAt = RandomFixture.randomPastInstant(),
            completedAt = RandomFixture.randomPastInstant(),
        )

    fun createValidUpdateTodoRequest(
        linkId: Long,
        title: String = RandomFixture.randomSentenceWithMax(50),
        reminderAt: Instant? =
            RandomFixture
                .futureDateTime(3, TimeUnit.DAYS)
                .toInstant()
                .toKotlinInstant(),
        repeatUntil: Instant? = null,
        repeatDays: List<RepeatDay>? = null,
        repeatTime: String? = null,
        repeatTimezone: String? = null,
    ): UpdateTodoRequest =
        UpdateTodoRequest(
            linkId = linkId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
        )

    fun createLinkTodoRequest(
        title: String = RandomFixture.randomSentenceWithMax(50),
        reminderAt: Instant? = null,
    ): LinkTodoToCreateRequest =
        LinkTodoToCreateRequest(
            title = title,
            reminderAt = reminderAt,
        )

    fun createUpdateLinkTodoRequest(
        todo: Todo,
        title: String = RandomFixture.randomSentenceWithMax(50),
        reminderAt: Instant? = todo.reminderAt,
    ): LinkTodoToUpdateRequest =
        LinkTodoToUpdateRequest(
            id = todo.id!!,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = todo.repeatUntil,
            repeatDays = todo.repeatDays,
            repeatTime =
                todo.repeatTime
                    ?.toString(),
            repeatTimezone =
                todo.repeatTimezone
                    ?.id,
        )

    fun createCompleteTodoRequest(isCompleted: Boolean): CompleteTodoRequest =
        CompleteTodoRequest(
            isCompleted = isCompleted,
        )
}
