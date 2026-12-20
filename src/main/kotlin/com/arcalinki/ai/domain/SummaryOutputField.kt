package com.arcalinki.ai.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SummaryOutputField(
    val value: String,
    val path: String,
    private val defaultType: OutputFieldType,
    val parent: SummaryOutputField? = null,
    val format: String? = null,
    val allowedValues: List<String> = emptyList(),
) {
    ID(value = "ID", path = "id", defaultType = OutputFieldType.NUMBER),
    TITLE(value = "TITLE", path = "title", defaultType = OutputFieldType.STRING),
    SUMMARY(value = "SUMMARY", path = "summary", defaultType = OutputFieldType.STRING),
    FOLDER_ID(value = "FOLDER_ID", path = "folderId", defaultType = OutputFieldType.NUMBER),
    TAGS(value = "TAGS", path = "tags", defaultType = OutputFieldType.STRING_ARRAY),

    @SerialName("TODOS")
    ACTIONS(value = "TODOS", path = "todos", defaultType = OutputFieldType.OBJECT_ARRAY),

    @SerialName("TODO_TITLE")
    ACTION_TITLE(value = "TODO_TITLE", path = "todos[].title", defaultType = OutputFieldType.STRING, parent = ACTIONS),

    @SerialName("TODO_REMINDER_AT")
    ACTION_REMINDER_AT(
        value = "TODO_REMINDER_AT",
        path = "todos[].reminderAt",
        defaultType = OutputFieldType.STRING,
        parent = ACTIONS,
        format = "date-time",
    ),
    SOURCE_ACCESS(
        value = "SOURCE_ACCESS",
        path = "sourceAccess",
        defaultType = OutputFieldType.STRING,
        allowedValues =
            listOf(
                "OK",
                "LOGIN_REQUIRED",
                "BOT_BLOCKED",
                "PAYWALL",
                "UNAVAILABLE",
                "NOT_FOUND",
                "UNSUPPORTED_CONTENT",
            ),
    ),
    ;

    companion object {
        fun fromStored(value: String): SummaryOutputField = entries.first { it.value == value }
    }

    val propertyName: String
        get() = path.substringAfterLast('.')

    fun type(provider: AiProviderType): OutputFieldType =
        if (provider == AiProviderType.CLAUDE &&
            defaultType == OutputFieldType.NUMBER
        ) {
            OutputFieldType.INTEGER
        } else {
            defaultType
        }

    fun isNullable(): Boolean = this == FOLDER_ID || this == ACTION_REMINDER_AT
}
