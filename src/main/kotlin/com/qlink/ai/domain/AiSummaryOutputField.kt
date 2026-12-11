package com.qlink.ai.domain

enum class AiSummaryOutputField(
    val path: String,
    private val defaultType: AiOutputFieldType,
    val parent: AiSummaryOutputField? = null,
    val format: String? = null,
) {
    ID(path = "id", defaultType = AiOutputFieldType.NUMBER),
    TITLE(path = "title", defaultType = AiOutputFieldType.STRING),
    SUMMARY(path = "summary", defaultType = AiOutputFieldType.STRING),
    FOLDER_ID(path = "folderId", defaultType = AiOutputFieldType.NUMBER),
    TAGS(path = "tags", defaultType = AiOutputFieldType.STRING_ARRAY),
    TODOS(path = "todos", defaultType = AiOutputFieldType.OBJECT_ARRAY),
    TODO_TITLE(path = "todos[].title", defaultType = AiOutputFieldType.STRING, parent = TODOS),
    TODO_REMINDER_AT(path = "todos[].reminderAt", defaultType = AiOutputFieldType.STRING, parent = TODOS, format = "date-time"),
    ;

    val propertyName: String
        get() = path.substringAfterLast('.')

    fun type(provider: AiProviderType): AiOutputFieldType =
        if (provider == AiProviderType.CLAUDE && defaultType == AiOutputFieldType.NUMBER) AiOutputFieldType.INTEGER else defaultType

    fun isNullable(provider: AiProviderType): Boolean = provider != AiProviderType.GEMINI && (this == FOLDER_ID || this == TODO_REMINDER_AT)
}
