package com.arcalinki.ai.domain

enum class ServerPromptVariable(
    val placeholderName: String,
    val description: String,
) {
    LINK_ID(placeholderName = "linkId", description = "링크 ID"),
    URL(placeholderName = "url", description = "요약할 링크 주소"),
    TITLE_INSTRUCTION(placeholderName = "titleInstruction", description = "제목 고정·자동에 따른 지시문"),
    ACTION_INSTRUCTION(placeholderName = "todoInstruction", description = "액션 생성 여부에 따른 지시문"),
    FOLDER_INSTRUCTION(placeholderName = "folderInstruction", description = "폴더 고정·자동에 따른 지시문"),
    TITLE_SECTION(placeholderName = "titleSection", description = "고정 제목 섹션(없으면 빈 글)"),
    FOLDER_SECTION(placeholderName = "folderSection", description = "고정 폴더 또는 폴더 목록 섹션"),
}
