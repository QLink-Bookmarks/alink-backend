package com.qlink.ai.domain

enum class SummaryOutputField(
    val path: String,
    private val defaultType: OutputFieldType,
    val parent: SummaryOutputField? = null,
    val format: String? = null,
) {
    ID(path = "id", defaultType = OutputFieldType.NUMBER),
    TITLE(path = "title", defaultType = OutputFieldType.STRING),
    SUMMARY(path = "summary", defaultType = OutputFieldType.STRING),
    FOLDER_ID(path = "folderId", defaultType = OutputFieldType.NUMBER),
    TAGS(path = "tags", defaultType = OutputFieldType.STRING_ARRAY),
    TODOS(path = "todos", defaultType = OutputFieldType.OBJECT_ARRAY),
    TODO_TITLE(path = "todos[].title", defaultType = OutputFieldType.STRING, parent = TODOS),
    TODO_REMINDER_AT(path = "todos[].reminderAt", defaultType = OutputFieldType.STRING, parent = TODOS, format = "date-time"),
    ;

    val propertyName: String
        get() = path.substringAfterLast('.')

    fun type(provider: AiProviderType): OutputFieldType =
        if (provider == AiProviderType.CLAUDE && defaultType == OutputFieldType.NUMBER) OutputFieldType.INTEGER else defaultType

    fun isNullable(provider: AiProviderType): Boolean = provider != AiProviderType.GEMINI && (this == FOLDER_ID || this == TODO_REMINDER_AT)
}
