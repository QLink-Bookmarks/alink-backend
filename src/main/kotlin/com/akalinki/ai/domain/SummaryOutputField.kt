package com.akalinki.ai.domain

enum class SummaryOutputField(
    val path: String,
    private val defaultType: OutputFieldType,
    val parent: SummaryOutputField? = null,
    val format: String? = null,
    val allowedValues: List<String> = emptyList(),
) {
    ID(path = "id", defaultType = OutputFieldType.NUMBER),
    TITLE(path = "title", defaultType = OutputFieldType.STRING),
    SUMMARY(path = "summary", defaultType = OutputFieldType.STRING),
    FOLDER_ID(path = "folderId", defaultType = OutputFieldType.NUMBER),
    TAGS(path = "tags", defaultType = OutputFieldType.STRING_ARRAY),
    TODOS(path = "todos", defaultType = OutputFieldType.OBJECT_ARRAY),
    TODO_TITLE(path = "todos[].title", defaultType = OutputFieldType.STRING, parent = TODOS),
    TODO_REMINDER_AT(
        path = "todos[].reminderAt",
        defaultType = OutputFieldType.STRING,
        parent = TODOS,
        format = "date-time",
    ),
    SOURCE_ACCESS(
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

    fun isNullable(): Boolean = this == FOLDER_ID || this == TODO_REMINDER_AT
}
