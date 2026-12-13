package com.qlink.support.fixture

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

object LegacyAiSummarySpec {
    const val RESPONSE_SCHEMA_NAME = "qlink_bookmark_summary_result"
    private const val TODO_TITLE_MAX_LENGTH = 50

    val systemInstruction: String =
        """
        - Always respond in Korean.
        - Always respond in the given JSON format.
        - If any safety issue may happen, don't block and just mention in the summary.
        - Use UTC timezone for reminderAt.
        - If there is no reasonable reminder datetime, set reminderAt to null.
        - If there is no todo, return an empty todos array.
        - Keep each todo title within $TODO_TITLE_MAX_LENGTH characters, including spaces.
        - Choose folderId from the given folders only. Use null for 미분류.
        - Return tags as short keywords extracted from the URL contents.
        """.trimIndent()

    val openAiJsonSchema: JsonObject =
        summarySchema(
            includeAdditionalProperties = true,
            nullableReminderAt = true,
            nullableFolderId = true,
        )

    val geminiResponseSchema: JsonObject =
        summarySchema(
            includeAdditionalProperties = false,
            nullableReminderAt = false,
            nullableFolderId = false,
        )

    val claudeJsonSchema: JsonObject =
        summarySchema(
            includeAdditionalProperties = true,
            nullableReminderAt = true,
            nullableFolderId = true,
            idType = "integer",
        )

    fun userPrompt(
        linkId: Long,
        url: String,
        title: String?,
        generateTodo: Boolean,
        folderId: Long?,
        foldersJson: String,
    ): String {
        val titleInstruction =
            if (title == null) {
                "Entitle the link to highlight what the user wants to know."
            } else {
                "Return the fixed title given below as `title` unchanged."
            }
        val todoInstruction =
            if (generateTodo) {
                "If the URL contents include any task with a deadline after today, add reasonable tasks which the user " +
                    "should do, including the final task for the deadline."
            } else {
                "Do not generate any tasks. Return an empty `todos` array."
            }
        val folderInstruction =
            if (folderId == null) {
                "Choose the most suitable folder id from the folders below. If none is suitable, set `folderId` null."
            } else {
                "Return the fixed folder id given below as `folderId`."
            }
        val titleSection = title?.let { "## Fixed Title\n- $it" }.orEmpty()
        val folderSection = folderId?.let { "## Fixed Folder ID\n- $it" } ?: "## Folders\n$foldersJson"
        return formatUserPrompt(
            linkId = linkId.toString(),
            url = url,
            titleInstruction = titleInstruction,
            todoInstruction = todoInstruction,
            folderInstruction = folderInstruction,
            titleSection = titleSection,
            folderSection = folderSection,
        )
    }

    val userPromptTemplate =
        formatUserPrompt(
            linkId = "{{linkId}}",
            url = "{{url}}",
            titleInstruction = "{{titleInstruction}}",
            todoInstruction = "{{todoInstruction}}",
            folderInstruction = "{{folderInstruction}}",
            titleSection = "{{titleSection}}",
            folderSection = "{{folderSection}}",
        )

    private fun formatUserPrompt(
        linkId: String,
        url: String,
        titleInstruction: String,
        todoInstruction: String,
        folderInstruction: String,
        titleSection: String,
        folderSection: String,
    ): String =
        """
            |    ## Instruction
            |    - Understand the contents in the URL given below by the user as a bookmark.
            |    - Paraphrase, summarize the contents in one line. Mention the deadline/state if included in the content.
            |    - $titleInstruction
            |    - $todoInstruction
            |    - $folderInstruction
            |
            |    ## Link ID
            |    - $linkId
            |
            |    ## URL
            |    - $url
            |
            |    $titleSection
            |    $folderSection
        """.trimMargin()

    private fun summarySchema(
        includeAdditionalProperties: Boolean,
        nullableReminderAt: Boolean,
        nullableFolderId: Boolean,
        idType: String = "number",
    ): JsonObject =
        buildJsonObject {
            put("type", "object")
            putAdditionalProperties(includeAdditionalProperties)
            putJsonObject("properties") {
                putJsonObject("id") {
                    put("type", idType)
                    put("description", "link id given in the prompt")
                }
                putJsonObject("title") {
                    put("type", "string")
                    put("description", "title of the url contents")
                }
                putJsonObject("summary") {
                    put("type", "string")
                    put(
                        key = "description",
                        value = "one-liner-summary of the url contents for the user who wants to see important information quickly",
                    )
                }
                putJsonObject("folderId") {
                    if (nullableFolderId) {
                        put(
                            "type",
                            buildJsonArray {
                                add(JsonPrimitive(idType))
                                add(JsonPrimitive("null"))
                            },
                        )
                    } else {
                        put("type", idType)
                    }
                    put("description", "folder id selected from the folders given in the prompt. Use null for 미분류.")
                }
                putJsonObject("tags") {
                    put("type", "array")
                    put("description", "short keywords extracted from the URL contents")
                    putJsonObject("items") {
                        put("type", "string")
                    }
                }
                putJsonObject("todos") {
                    put("type", "array")
                    put("description", "reasonable tasks which the user should do if the URL content includes any task or deadline")
                    putJsonObject("items") {
                        put("type", "object")
                        putAdditionalProperties(includeAdditionalProperties)
                        putJsonObject("properties") {
                            putJsonObject("title") {
                                put("type", "string")
                                put("description", "title of the todo within $TODO_TITLE_MAX_LENGTH characters, including spaces")
                            }
                            putJsonObject("reminderAt") {
                                if (nullableReminderAt) {
                                    put(
                                        "type",
                                        buildJsonArray {
                                            add(JsonPrimitive("string"))
                                            add(JsonPrimitive("null"))
                                        },
                                    )
                                } else {
                                    put("type", "string")
                                }
                                put("format", "date-time")
                                put(
                                    "description",
                                    "todo reminder datetime in UTC timezone. Use null if no reasonable reminder datetime exists.",
                                )
                            }
                        }
                        putRequired("title", "reminderAt")
                    }
                }
            }
            putRequired("id", "title", "summary", "folderId", "tags", "todos")
        }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putAdditionalProperties(enabled: Boolean) {
        if (enabled) {
            put("additionalProperties", false)
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putRequired(vararg values: String) {
        putJsonArray("required") {
            values.forEach { add(JsonPrimitive(it)) }
        }
    }
}
