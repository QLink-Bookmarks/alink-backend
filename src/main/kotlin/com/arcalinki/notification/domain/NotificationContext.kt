package com.arcalinki.notification.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class NotificationContext(
    val value: String,
) {
    @SerialName("TODO")
    ACTION("TODO"),

    @SerialName("ANNOUNCE")
    ANNOUNCE("ANNOUNCE"),
    ;

    companion object {
        fun from(value: String): NotificationContext? =
            entries.firstOrNull {
                it.value
                    .equals(value, ignoreCase = true)
            }

        fun fromStored(value: String): NotificationContext = entries.first { it.value == value }
    }
}
