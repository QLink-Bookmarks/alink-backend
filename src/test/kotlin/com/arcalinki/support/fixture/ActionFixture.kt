package com.arcalinki.support.fixture

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.dto.CompleteActionRequest
import com.arcalinki.action.dto.LinkActionToCreateRequest
import com.arcalinki.action.dto.LinkActionToUpdateRequest
import com.arcalinki.action.dto.UpdateActionRequest
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

object ActionFixture {
    fun createRandomActionOf(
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
    ): Action =
        Action(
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

    fun createRescheduledActionOf(
        action: Action,
        reminderAt: Instant,
    ): Action =
        action.update(
            linkId = action.linkId,
            title = action.title,
            reminderAt = reminderAt,
            repeatUntil = action.repeatUntil,
            repeatDays = action.repeatDays,
            repeatTime =
                action.repeatTime
                    ?.toString(),
            repeatTimezone =
                action.repeatTimezone
                    ?.id,
            now =
                Clock.System
                    .now(),
        )

    fun createRepeatingActionOf(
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
    ): Action =
        createRandomActionOf(
            linkId = linkId,
            ownerId = ownerId,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
        )

    fun createOverdueCompletedActionOf(
        linkId: Long,
        ownerId: Long,
    ): Action =
        createRandomActionOf(
            linkId = linkId,
            ownerId = ownerId,
            reminderAt = RandomFixture.randomPastInstant(),
            completedAt = RandomFixture.randomPastInstant(),
        )

    fun createValidUpdateActionRequest(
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
    ): UpdateActionRequest =
        UpdateActionRequest(
            linkId = linkId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
        )

    fun createLinkActionRequest(
        title: String = RandomFixture.randomSentenceWithMax(50),
        reminderAt: Instant? = null,
    ): LinkActionToCreateRequest =
        LinkActionToCreateRequest(
            title = title,
            reminderAt = reminderAt,
        )

    fun createUpdateLinkActionRequest(
        action: Action,
        title: String = RandomFixture.randomSentenceWithMax(50),
        reminderAt: Instant? = action.reminderAt,
    ): LinkActionToUpdateRequest =
        LinkActionToUpdateRequest(
            id = action.id!!,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = action.repeatUntil,
            repeatDays = action.repeatDays,
            repeatTime =
                action.repeatTime
                    ?.toString(),
            repeatTimezone =
                action.repeatTimezone
                    ?.id,
        )

    fun createCompleteActionRequest(isCompleted: Boolean): CompleteActionRequest =
        CompleteActionRequest(
            isCompleted = isCompleted,
        )
}
