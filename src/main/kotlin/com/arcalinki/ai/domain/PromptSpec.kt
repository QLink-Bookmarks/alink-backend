package com.arcalinki.ai.domain

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireNotBlank
import com.arcalinki.common.error.requireNotOver
import kotlin.time.Instant

class PromptSpec(
    val id: Long? = null,
    val providerId: Long?,
    val type: PromptSpecType,
    val content: String,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
) {
    fun changeContent(
        content: String,
        now: Instant,
    ): PromptSpec {
        validateContent(type = type, content = content)
        if (this.content == content) return this
        return PromptSpec(
            id = id,
            providerId = providerId,
            type = type,
            content = content,
            createdAt = createdAt,
            updatedAt = now,
        )
    }

    fun render(
        variables: List<PromptVariable>,
        commonVariables: List<PromptVariable>,
        serverVariables: Map<ServerPromptVariable, String> = emptyMap(),
    ): String {
        val values =
            variables.associate { it.name to it.value } +
                commonVariables.associate { COMMON_PREFIX + it.name to it.value } +
                serverVariables.mapKeys { it.key.placeholderName }
        return placeholderPattern.replace(content) { values[it.groupValues[1]] ?: it.value }
    }

    fun renderSummary(
        variables: List<PromptVariable>,
        commonVariables: List<PromptVariable>,
        linkId: Long,
        url: String,
        fixedTitle: String?,
        fixedFolderId: Long?,
        foldersJson: String,
        generateAction: Boolean,
    ): String {
        val titleInstruction =
            if (fixedTitle == null) {
                "Entitle the link to highlight what the user wants to know."
            } else {
                "Return the fixed title given below as `title` unchanged."
            }
        val folderInstruction =
            if (fixedFolderId == null) {
                "Choose the most suitable folder id from the folders below. If none is suitable, set `folderId` null."
            } else {
                "Return the fixed folder id given below as `folderId`."
            }
        val actionInstruction =
            if (generateAction) {
                "If the URL contents include any task with a deadline after today, " +
                    "add reasonable tasks which the user should do, including the final task for the deadline."
            } else {
                "Do not generate any tasks. Return an empty `todos` array."
            }
        return render(
            variables = variables,
            commonVariables = commonVariables,
            serverVariables =
                mapOf(
                    ServerPromptVariable.LINK_ID to linkId.toString(),
                    ServerPromptVariable.URL to url,
                    ServerPromptVariable.TITLE_INSTRUCTION to titleInstruction,
                    ServerPromptVariable.ACTION_INSTRUCTION to actionInstruction,
                    ServerPromptVariable.FOLDER_INSTRUCTION to folderInstruction,
                    ServerPromptVariable.TITLE_SECTION to
                        fixedTitle
                            ?.let { fixedTitleSection(it) }
                            .orEmpty(),
                    ServerPromptVariable.FOLDER_SECTION to
                        folderSection(fixedFolderId = fixedFolderId, foldersJson = foldersJson),
                ),
        )
    }

    private fun fixedTitleSection(title: String): String =
        """
        ## Fixed Title
        - $title
        """.trimIndent()

    private fun folderSection(
        fixedFolderId: Long?,
        foldersJson: String,
    ): String =
        if (fixedFolderId == null) {
            """
            ## Folders
            $foldersJson
            """.trimIndent()
        } else {
            """
            ## Fixed Folder ID
            - $fixedFolderId
            """.trimIndent()
        }

    internal fun placeholderNames(): Set<String> =
        placeholderPattern
            .findAll(content)
            .map { it.groupValues[1] }
            .toSet()

    internal fun commonVariableNames(): Set<String> =
        placeholderNames()
            .filter { it.startsWith(COMMON_PREFIX) }
            .map { it.removePrefix(COMMON_PREFIX) }
            .toSet()

    companion object {
        internal const val COMMON_PREFIX = "common."
        private const val MAX_PROMPT_LENGTH = 10_000
        private val placeholderPattern = Regex("""\{\{((?:common\.)?${PromptVariable.NAME_PATTERN})\}\}""")

        fun create(
            providerId: Long?,
            type: PromptSpecType,
            content: String,
            now: Instant,
        ): PromptSpec {
            validateContent(type = type, content = content)
            return PromptSpec(providerId = providerId, type = type, content = content, updatedAt = now)
        }

        private fun validateContent(
            type: PromptSpecType,
            content: String,
        ) {
            when (type) {
                PromptSpecType.SYSTEM -> {
                    content.requireNotBlank(ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK)
                    content.requireNotOver(MAX_PROMPT_LENGTH, ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_OVER_MAX)
                }

                PromptSpecType.USER -> {
                    content.requireNotOver(MAX_PROMPT_LENGTH, ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_OVER_MAX)
                }
            }
        }
    }
}
