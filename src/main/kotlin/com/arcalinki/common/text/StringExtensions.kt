package com.arcalinki.common.text

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import java.security.MessageDigest
import java.text.Normalizer
import kotlin.time.Instant

private const val ELLIPSIS = "…"
private val WHITESPACE_RUN = Regex("(?U)\\s+")

/**
 * 문자열이 [maxLength]를 넘으면 뒤를 잘라 마지막에 […]를 붙인다.
 * 반환 길이는 항상 [maxLength] 이하이며, […] 한 글자를 길이에 포함한다.
 */
fun String.truncate(maxLength: Int): String =
    if (length <= maxLength) {
        this
    } else {
        take((maxLength - ELLIPSIS.length).coerceAtLeast(0)) + ELLIPSIS
    }

fun String.takeKeepingSurrogatePairs(maxLength: Int): String =
    take(maxLength).let { head ->
        if (head
                .lastOrNull()
                ?.isHighSurrogate() == true
        ) {
            head.dropLast(1)
        } else {
            head
        }
    }

fun String.toNfc(): String = Normalizer.normalize(this, Normalizer.Form.NFC)

fun String.collapseWhitespace(): String = replace(WHITESPACE_RUN, " ").trim()

fun String.compareAsDottedNumber(other: String): Int {
    val segments = split('.')
    val otherSegments = other.split('.')

    for (index in 0 until maxOf(segments.size, otherSegments.size)) {
        val segment =
            segments
                .getOrNull(index)
                .orEmpty()
                .trimStart('0')
        val otherSegment =
            otherSegments
                .getOrNull(index)
                .orEmpty()
                .trimStart('0')
        val lengthOrder =
            segment.length
                .compareTo(otherSegment.length)
        if (lengthOrder != 0) return lengthOrder

        val digitOrder = segment.compareTo(otherSegment)
        if (digitOrder != 0) return digitOrder
    }

    return 0
}

fun String.parseUtcDayStart(): Instant {
    if (length != 10) {
        throw BusinessException(ErrorCode.COMMON_BAD_REQUEST)
    }

    return try {
        Instant.parse("${this}T00:00:00Z")
    } catch (_: IllegalArgumentException) {
        throw BusinessException(ErrorCode.COMMON_BAD_REQUEST)
    }
}

fun String.sha256Hex(): String =
    MessageDigest
        .getInstance("SHA-256")
        .digest(encodeToByteArray())
        .joinToString("") { "%02x".format(it) }
