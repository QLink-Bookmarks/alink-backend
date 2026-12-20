package com.arcalinki.ai.domain

import com.arcalinki.support.fixture.LegacyAiSummarySpec
import com.arcalinki.support.fixture.PromptFixture
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class PromptSpecSummaryRenderTest :
    BehaviorSpec({
        Given("기본 요약 프롬프트 틀") {
            val prompt =
                PromptFixture.spec(
                    type = PromptSpecType.USER,
                    content = LegacyAiSummarySpec.userPromptTemplate,
                )
            val linkId = RandomFixture.randomId()
            val url = RandomFixture.randomUrl()
            val title = RandomFixture.randomSentenceWithMax(40)
            val folderId = RandomFixture.randomId()
            val foldersJson = """[{"id":$folderId,"title":"{{url}}"}]"""

            listOf(null, title).forEach { fixedTitle ->
                listOf(null, folderId).forEach { fixedFolderId ->
                    listOf(false, true).forEach { generateAction ->
                        When(
                            "고정 제목 여부 ${fixedTitle != null}, 고정 폴더 여부 ${fixedFolderId != null}, 액션 생성 여부 $generateAction",
                        ) {
                            Then("일곱 서버 변수를 채운 결과가 기존 프롬프트와 줄바꿈까지 같다") {
                                val rendered =
                                    prompt.renderSummary(
                                        variables = emptyList(),
                                        commonVariables = emptyList(),
                                        linkId = linkId,
                                        url = url,
                                        fixedTitle = fixedTitle,
                                        fixedFolderId = fixedFolderId,
                                        foldersJson = foldersJson,
                                        generateAction = generateAction,
                                    )
                                rendered shouldBe
                                    LegacyAiSummarySpec.userPrompt(
                                        linkId = linkId,
                                        url = url,
                                        title = fixedTitle,
                                        folderId = fixedFolderId,
                                        foldersJson = foldersJson,
                                        generateAction = generateAction,
                                    )
                            }
                        }
                    }
                }
            }
        }
    })
