package com.arcalinki.action.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.error.requireNotOver
import com.arcalinki.common.error.requireTrue
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

private const val MAX_TITLE_LENGTH = 50
private val DEFAULT_REPEAT_TIMEZONE = ZoneId.of("UTC")
private val REPEAT_TIME_REGEX = Regex("""\d{2}:\d{2}""")

class Action(
    val id: Long? = null,
    val linkId: Long,
    val ownerId: Long,
    val title: String,
    val reminderAt: Instant? = null,
    val repeatUntil: Instant? = null,
    val repeatDays: List<RepeatDay>? = null,
    val repeatTime: LocalTime? = null,
    repeatTimezone: ZoneId? = null,
    val completedAt: Instant? = null,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
) {
    val repeatTimezone: ZoneId? =
        if (repeatUntil != null && repeatDays != null && repeatTime != null) {
            repeatTimezone ?: DEFAULT_REPEAT_TIMEZONE
        } else {
            repeatTimezone
        }

    init {
        validateTitle(title)
        validateRepeat()
    }

    val isCompleted: Boolean
        get() = completedAt != null

    fun isOverdue(now: Instant): Boolean = !isCompleted && reminderAt?.let { it < now } == true

    fun status(now: Instant): ActionStatus =
        when {
            isCompleted -> ActionStatus.COMPLETED
            isOverdue(now) -> ActionStatus.OVERDUE
            else -> ActionStatus.ACTIVE
        }

    fun isDueSoon(now: Instant): Boolean =
        !isCompleted && reminderAt?.let { it >= now && it < now + DUE_SOON_WINDOW } == true

    fun validateOwner(ownerId: Long) {
        if (this.ownerId != ownerId) {
            throw BusinessException(ErrorCode.ACTION_DIFFERENT_OWNER)
        }
    }

    fun isDifferentLink(linkId: Long): Boolean = this.linkId != linkId

    fun patch(
        title: String? = null,
        reminderAt: Instant? = null,
        repeatUntil: Instant? = null,
        repeatDays: List<RepeatDay>? = null,
        repeatTime: String? = null,
        repeatTimezone: String? = null,
        now: Instant,
    ): Action =
        update(
            linkId = linkId,
            title = title ?: this.title,
            reminderAt = reminderAt ?: this.reminderAt,
            repeatUntil = repeatUntil ?: this.repeatUntil,
            repeatDays = repeatDays ?: this.repeatDays,
            repeatTime =
                repeatTime ?: this.repeatTime
                    ?.toString(),
            repeatTimezone =
                repeatTimezone ?: this.repeatTimezone
                    ?.id,
            now = now,
        )

    fun update(
        linkId: Long,
        title: String,
        reminderAt: Instant?,
        repeatUntil: Instant?,
        repeatDays: List<RepeatDay>?,
        repeatTime: String?,
        repeatTimezone: String?,
        now: Instant,
    ): Action =
        create(
            id = this.id,
            linkId = linkId,
            ownerId = this.ownerId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
            completedAt = this.completedAt,
            createdAt = this.createdAt,
            updatedAt = this.updatedAt,
            now = now,
            previousReminderAt = this.reminderAt,
        )

    fun setNextReminder(now: Instant): Action {
        if (!hasRepeat) {
            return this
        }

        if (repeatUntil!! < now) {
            return copyWith(reminderAt = null)
        }

        val zoneId = repeatTimezone!!
        val localNow =
            now
                .toJavaInstant()
                .atZone(zoneId)
        val nextReminder =
            repeatDays!!
                .map { repeatDay ->
                    val daysUntil = (repeatDay.dayOfWeek.value - localNow.dayOfWeek.value + 7) % 7
                    val candidateDate =
                        localNow
                            .toLocalDate()
                            .plusDays(daysUntil.toLong())
                    val candidate =
                        candidateDate
                            .atTime(repeatTime!!)
                            .atZone(zoneId)
                    val candidateInstant =
                        candidate
                            .toInstant()
                            .toKotlinInstant()

                    if (candidateInstant > now) {
                        candidate
                    } else {
                        candidate.plusWeeks(1)
                    }
                }.minBy { it.toInstant() }
                .toInstant()
                .toKotlinInstant()

        return copyWith(
            reminderAt = nextReminder.takeIf { it <= repeatUntil },
        )
    }

    fun complete(completedAt: Instant): Action =
        if (isCompleted) {
            this
        } else {
            Action(
                id = id,
                linkId = linkId,
                ownerId = ownerId,
                title = title,
                reminderAt = reminderAt,
                repeatUntil = repeatUntil,
                repeatDays = repeatDays,
                repeatTime = repeatTime,
                repeatTimezone = repeatTimezone,
                completedAt = completedAt,
                createdAt = createdAt,
                updatedAt = updatedAt,
            )
        }

    fun incomplete(): Action =
        if (!isCompleted) {
            this
        } else {
            Action(
                id = id,
                linkId = linkId,
                ownerId = ownerId,
                title = title,
                reminderAt = reminderAt,
                repeatUntil = repeatUntil,
                repeatDays = repeatDays,
                repeatTime = repeatTime,
                repeatTimezone = repeatTimezone,
                completedAt = null,
                createdAt = createdAt,
                updatedAt = updatedAt,
            )
        }

    val hasRepeat: Boolean
        get() = repeatUntil != null && repeatDays != null && repeatTime != null

    private fun validateTitle(title: String) {
        title
            .isNotBlank()
            .requireTrue(ErrorCode.ACTION_TITLE_BLANK)
        title.requireNotOver(MAX_TITLE_LENGTH, ErrorCode.ACTION_TITLE_OVER_MAX)
    }

    private fun validateRepeat() {
        val repeatFieldCount = listOf(repeatUntil, repeatDays, repeatTime).count { it != null }
        (repeatFieldCount == 0 || repeatFieldCount == 3).requireTrue(ErrorCode.ACTION_REPEAT_FIELDS_INCOMPLETE)

        repeatDays
            ?.isEmpty()
            ?.requireFalse(ErrorCode.ACTION_REPEAT_DAYS_EMPTY)
    }

    private fun copyWith(reminderAt: Instant?): Action =
        Action(
            id = id,
            linkId = linkId,
            ownerId = ownerId,
            title = title,
            reminderAt = reminderAt,
            repeatUntil = repeatUntil,
            repeatDays = repeatDays,
            repeatTime = repeatTime,
            repeatTimezone = repeatTimezone,
            completedAt = completedAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )

    companion object {
        val DUE_SOON_WINDOW = 24.hours

        fun create(
            id: Long? = null,
            linkId: Long,
            ownerId: Long,
            title: String,
            reminderAt: Instant?,
            repeatUntil: Instant?,
            repeatDays: List<RepeatDay>?,
            repeatTime: String?,
            repeatTimezone: String?,
            completedAt: Instant? = null,
            createdAt: Instant? = null,
            updatedAt: Instant? = null,
            now: Instant,
        ): Action =
            create(
                id = id,
                linkId = linkId,
                ownerId = ownerId,
                title = title,
                reminderAt = reminderAt,
                repeatUntil = repeatUntil,
                repeatDays = repeatDays,
                repeatTime = repeatTime,
                repeatTimezone = repeatTimezone,
                completedAt = completedAt,
                createdAt = createdAt,
                updatedAt = updatedAt,
                now = now,
                previousReminderAt = null,
            )

        private fun create(
            id: Long?,
            linkId: Long,
            ownerId: Long,
            title: String,
            reminderAt: Instant?,
            repeatUntil: Instant?,
            repeatDays: List<RepeatDay>?,
            repeatTime: String?,
            repeatTimezone: String?,
            completedAt: Instant?,
            createdAt: Instant?,
            updatedAt: Instant?,
            now: Instant,
            previousReminderAt: Instant?,
        ): Action {
            val parsedRepeatTime = parseRepeatTime(repeatTime)
            val hasCompleteRepeat = hasCompleteRepeat(repeatUntil, repeatDays, parsedRepeatTime)
            if (!hasCompleteRepeat && reminderAt != null && reminderAt != previousReminderAt) {
                (reminderAt > now).requireTrue(ErrorCode.ACTION_REMINDER_AT_INVALID)
            }
            val parsedRepeatTimezone =
                parseRepeatTimezone(
                    repeatUntil = repeatUntil,
                    repeatDays = repeatDays,
                    repeatTime = parsedRepeatTime,
                    repeatTimezone = repeatTimezone,
                )
            val action =
                Action(
                    id = id,
                    linkId = linkId,
                    ownerId = ownerId,
                    title = title,
                    reminderAt = reminderAt.takeIf { !hasCompleteRepeat },
                    repeatUntil = repeatUntil,
                    repeatDays = repeatDays,
                    repeatTime = parsedRepeatTime,
                    repeatTimezone = parsedRepeatTimezone,
                    completedAt = completedAt,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                )

            return action.takeIf { !it.hasRepeat } ?: action.setNextReminder(now)
        }

        fun parseRepeatTime(repeatTime: String?): LocalTime? {
            if (repeatTime == null) return null

            if (!REPEAT_TIME_REGEX.matches(repeatTime)) {
                throw BusinessException(ErrorCode.ACTION_REPEAT_TIME_INVALID)
            }

            return try {
                LocalTime.parse(repeatTime)
            } catch (exception: DateTimeParseException) {
                throw BusinessException(ErrorCode.ACTION_REPEAT_TIME_INVALID, exception)
            }
        }

        fun parseRepeatTimezone(
            repeatUntil: Instant?,
            repeatDays: List<RepeatDay>?,
            repeatTime: LocalTime?,
            repeatTimezone: String?,
        ): ZoneId? {
            val hasRepeat = repeatUntil != null && repeatDays != null && repeatTime != null
            if (!hasRepeat) {
                return repeatTimezone?.toZoneId()
            }

            return repeatTimezone?.toZoneId() ?: DEFAULT_REPEAT_TIMEZONE
        }

        private fun hasCompleteRepeat(
            repeatUntil: Instant?,
            repeatDays: List<RepeatDay>?,
            repeatTime: LocalTime?,
        ): Boolean = repeatUntil != null && repeatDays != null && repeatTime != null

        private fun String.toZoneId(): ZoneId =
            try {
                ZoneId.of(this)
            } catch (exception: RuntimeException) {
                throw BusinessException(ErrorCode.ACTION_REPEAT_TIMEZONE_INVALID, exception)
            }
    }
}
