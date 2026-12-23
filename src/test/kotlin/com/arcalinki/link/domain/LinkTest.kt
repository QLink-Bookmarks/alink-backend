package com.arcalinki.link.domain

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.SourceType
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.net.URI
import kotlin.time.Duration.Companion.days

class LinkTest :
    BehaviorSpec({
        Given("AI 정리를 진행 중인 링크") {
            val ownerId = RandomFixture.randomId()
            val jobId = RandomFixture.randomId()

            When("현재 제목이 대기 제목과 다르면") {
                val link = LinkFixture.createRandomLinkOf(ownerId = ownerId, status = LinkStatus.G)

                Then("실패 상태로 바꾸고 제목을 유지한다") {
                    val failed = link.failAiSummary(jobId)

                    failed.title shouldBe link.title
                    failed.status shouldBe LinkStatus.F
                    failed.lastAiJobId shouldBe jobId
                }
            }

            When("현재 제목이 대기 제목이면") {
                val url = RandomFixture.randomUrl()
                val link =
                    LinkFixture.createRandomLinkOf(
                        ownerId = ownerId,
                        url = url,
                        title = "AI 생성 대기 중 - ${URI(url).host}",
                        status = LinkStatus.G,
                    )

                Then("실패 상태로 바꾸고 호스트를 포함한 실패 제목을 적용한다") {
                    val failed = link.failAiSummary(jobId)

                    failed.title shouldBe "AI 생성 실패 - ${URI(link.url).host}"
                    failed.status shouldBe LinkStatus.F
                    failed.lastAiJobId shouldBe jobId
                }
            }
        }

        Given("잊고 있던 링크에서 제외하지 않은 링크") {
            val link = LinkFixture.createRandomLinkOf(ownerId = RandomFixture.randomId())
            val now = RandomFixture.randomPastInstant()

            When("제외하면") {
                Then("제외 시각이 채워진 링크를 돌려준다") {
                    link
                        .changeForgottenExclusion(isExcluded = true, now = now)!!
                        .forgottenExcludedAt shouldBe now
                }
            }

            When("제외하지 않음으로 설정하면") {
                Then("저장할 변경이 없다") {
                    link.changeForgottenExclusion(isExcluded = false, now = now) shouldBe null
                }
            }
        }

        Given("잊고 있던 링크에서 이미 제외한 링크") {
            val excludedAt = RandomFixture.randomPastInstant()
            val link =
                LinkFixture.createRandomLinkOf(
                    ownerId = RandomFixture.randomId(),
                    forgottenExcludedAt = excludedAt,
                )
            val now = excludedAt + 1.days

            When("다시 제외하면") {
                Then("저장할 변경이 없고 처음 제외 시각을 유지한다") {
                    link.changeForgottenExclusion(isExcluded = true, now = now) shouldBe null
                    link.forgottenExcludedAt shouldBe excludedAt
                }
            }

            When("제외하지 않음으로 설정하면") {
                Then("제외 시각이 비워진 링크를 돌려준다") {
                    link
                        .changeForgottenExclusion(isExcluded = false, now = now)!!
                        .forgottenExcludedAt shouldBe null
                }
            }
        }

        Given("폴더의 현재 공개 상태와 링크의 공개 상태") {
            val link =
                LinkFixture.createRandomLinkOf(
                    ownerId = RandomFixture.randomId(),
                    folderId = RandomFixture.randomId(),
                    isPublic = true,
                )
            val now = RandomFixture.randomPastInstant()

            When("신규 링크 공개값을 생략하면") {
                Then("목적지의 활성 공개 상태가 있으면 그대로 사용한다") {
                    Link.resolveNewVisibility(folderIsPublic = true, isPublic = null, now = now) shouldBe now
                    Link.resolveNewVisibility(folderIsPublic = false, isPublic = null, now = now) shouldBe null
                }
            }

            When("신규 링크에 비공개를 지정하면") {
                Then("공개 폴더에서도 링크에 공개 상태가 없다") {
                    Link.resolveNewVisibility(folderIsPublic = true, isPublic = false, now = now) shouldBe null
                }
            }

            When("비공개 목적지의 새 링크에 공개를 지정하면") {
                val create = { Link.resolveNewVisibility(folderIsPublic = false, isPublic = true, now = now) }
                Then("공개 조건 오류가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_PUBLIC_FOLDER_REQUIRED.message,
                    ) { create() }
                }
            }

            When("공개값 지정 없이 이동 또는 복사하면") {
                Then("출발지에서 유효하고 목적지도 공개 중일 때만 링크를 공개한다") {
                    link.resolveUpdatedVisibility(
                        sourceIsPublic = true,
                        targetIsPublic = true,
                        isPublic = null,
                        now = now,
                    ) shouldBe link.turnsPublicAt
                    link.resolveUpdatedVisibility(
                        sourceIsPublic = false,
                        targetIsPublic = true,
                        isPublic = null,
                        now = now,
                    ) shouldBe null
                    link.resolveUpdatedVisibility(
                        sourceIsPublic = true,
                        targetIsPublic = false,
                        isPublic = null,
                        now = now,
                    ) shouldBe
                        null
                }
            }

            When("이미 공개된 링크를 다시 공개하면") {
                Then("기존 공개 시각을 보존한다") {
                    link.resolveUpdatedVisibility(
                        sourceIsPublic = true,
                        targetIsPublic = true,
                        isPublic = true,
                        now = now,
                    ) shouldBe link.turnsPublicAt
                }
            }

            When("공개 링크를 비공개 폴더로 이동하면서 공개를 지정하면") {
                val update = {
                    link.resolveUpdatedVisibility(
                        sourceIsPublic = true,
                        targetIsPublic = false,
                        isPublic = true,
                        now = now,
                    )
                }
                Then("공개 조건 오류가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_PUBLIC_FOLDER_REQUIRED.message,
                    ) { update() }
                }
            }

            When("다른 사람이 기존 링크 공개 변경에 필요한 소유권을 확인하면") {
                val validate = { link.validateOwner(RandomFixture.randomId()) }
                Then("링크 소유자 오류가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_DIFFERENT_OWNER.message) { validate() }
                }
            }
        }

        Given("생성 테스트") {
            val ownerId = RandomFixture.randomId()
            val folderId = RandomFixture.randomId()
            val url = RandomFixture.randomUrl()
            val title = RandomFixture.randomSentenceWithMax(300)
            val summary = RandomFixture.randomSentenceWithMax(10_000)
            val tags = RandomFixture.randomSentenceList()
            val thumbnailUrl = RandomFixture.randomUrl()
            val sourceType = LinkFixture.randomRequestSourceType()
            val previewBaseUrl = RandomFixture.randomPreviewBaseUrl()
            val previewEnvironment = RandomFixture.randomPreviewEnvironment()

            When("링크 생성을") {
                val actual =
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = url,
                        title = title,
                        summary = summary,
                        tags = tags,
                        sourceType = sourceType,
                    )

                Then("성공한다") {
                    actual shouldNotBe null
                    actual.ownerId shouldBe ownerId
                    actual.folderId shouldBe folderId
                    actual.title shouldBe title
                    actual.summary shouldBe summary
                    actual.tags shouldBe tags.distinct()
                    actual.sourceType shouldBe sourceType
                }
            }

            When("중복 태그로 링크를 생성하면") {
                val firstTag = "${RandomFixture.randomSentenceWithMax(10)}-${RandomFixture.randomId()}"
                val secondTag = "${RandomFixture.randomSentenceWithMax(10)}-${RandomFixture.randomId()}"
                val thirdTag = "${RandomFixture.randomSentenceWithMax(10)}-${RandomFixture.randomId()}"
                val duplicatedTags = listOf(firstTag, secondTag, firstTag, thirdTag, secondTag)

                val actual =
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = url,
                        title = title,
                        summary = summary,
                        tags = duplicatedTags,
                        sourceType = sourceType,
                    )

                Then("처음 등장한 순서대로 중복 태그를 제거한다") {
                    actual.tags shouldBe listOf(firstTag, secondTag, thirdTag)
                }
            }

            When("URL이 공백이면") {
                val emptyCreate = {
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = "",
                        title = title,
                        summary = summary,
                        tags = tags,
                        sourceType = sourceType,
                        thumbnailUrl = thumbnailUrl,
                    )
                }
                val blankCreate = {
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = " ",
                        title = title,
                        summary = summary,
                        tags = tags,
                        sourceType = sourceType,
                        thumbnailUrl = thumbnailUrl,
                    )
                }

                Then("생성을 실패한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_URL_BLANK.message) {
                        emptyCreate()
                    }

                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_URL_BLANK.message) {
                        blankCreate()
                    }
                }
            }

            When("URL의 host가 없으면") {
                val wrongHostCreate = {
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = "https://.com",
                        title = title,
                        summary = summary,
                        tags = tags,
                        sourceType = sourceType,
                        thumbnailUrl = thumbnailUrl,
                    )
                }

                Then("생성을 실패한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_URL_WRONG_HOST.message) {
                        wrongHostCreate()
                    }
                }
            }

            When("URL이 웹 프로토콜이 아니면") {
                val notWebCreate = {
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = "file://google.com",
                        title = title,
                        summary = summary,
                        tags = tags,
                        sourceType = sourceType,
                        thumbnailUrl = thumbnailUrl,
                    )
                }

                Then("생성을 실패한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_URL_NOT_HTTP.message) {
                        notWebCreate()
                    }
                }
            }

            When("URL에 스킴이 없으면") {
                val noSchemeCreate = {
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = "//example-${RandomFixture.randomId()}.com/x",
                        title = title,
                        summary = summary,
                        tags = tags,
                        sourceType = sourceType,
                    )
                }

                Then("생성을 실패한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_URL_NOT_HTTP.message) {
                        noSchemeCreate()
                    }
                }
            }

            When("제목이 공백이면") {
                val emptyCreate = {
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = url,
                        title = "",
                        summary = summary,
                        tags = tags,
                        sourceType = sourceType,
                        thumbnailUrl = thumbnailUrl,
                    )
                }
                val blankCreate = {
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = url,
                        title = " ",
                        summary = summary,
                        tags = tags,
                        sourceType = sourceType,
                        thumbnailUrl = thumbnailUrl,
                    )
                }

                Then("생성을 실패한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_TITLE_BLANK.message) {
                        emptyCreate()
                    }

                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_TITLE_BLANK.message) {
                        blankCreate()
                    }
                }
            }

            When("제목이 최대 300자를 넘으면") {
                val overMaxCreate = {
                    Link(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = url,
                        title = RandomFixture.randomSentence(301, 400),
                        summary = summary,
                        tags = tags,
                        sourceType = sourceType,
                        thumbnailUrl = thumbnailUrl,
                    )
                }

                Then("생성을 실패한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_TITLE_OVER_MAX.message) {
                        overMaxCreate()
                    }
                }
            }

            When("썸네일 URL이 있을 때 host가 없으면") {
                val wrongHostCreate = {
                    Link.createFromRequest(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = url,
                        title = title,
                        summary = summary,
                        memo = null,
                        tags = tags,
                        sourceType = sourceType,
                        thumbnailUrl = "https://.com",
                        faviconUrl = null,
                        isVideo = false,
                        status = LinkStatus.C,
                        previewPublicBaseUrl = previewBaseUrl,
                        previewEnvironment = previewEnvironment,
                    )
                }

                Then("생성을 실패한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_THUMBNAIL_URL_NOT_ALLOWED.message) {
                        wrongHostCreate()
                    }
                }
            }

            When("썸네일 URL이 있을 때 URL이 웹 프로토콜이 아니면") {
                val notWebCreate = {
                    Link.createFromRequest(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = url,
                        title = title,
                        summary = summary,
                        memo = null,
                        tags = tags,
                        sourceType = sourceType,
                        thumbnailUrl = "file://google.com",
                        faviconUrl = null,
                        isVideo = false,
                        status = LinkStatus.C,
                        previewPublicBaseUrl = previewBaseUrl,
                        previewEnvironment = previewEnvironment,
                    )
                }

                Then("생성을 실패한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_THUMBNAIL_URL_NOT_ALLOWED.message) {
                        notWebCreate()
                    }
                }
            }
        }

        Given("소유자 검증 테스트") {
            val ownerId = RandomFixture.randomId()
            val link = LinkFixture.createRandomLinkOf(ownerId = ownerId)

            When("소유자 검증을") {
                val validate = {
                    link.validateOwner(ownerId)
                }

                Then("성공한다") {
                    shouldNotThrow<BusinessException> {
                        validate()
                    }
                }
            }

            When("다른 소유자로 검증하면") {
                val otherOwnerId = ownerId + 1
                val validate = {
                    link.validateOwner(otherOwnerId)
                }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_DIFFERENT_OWNER.message) {
                        validate()
                    }
                }
            }
        }

        Given("수정 테스트") {
            val ownerId = RandomFixture.randomId()
            val link = LinkFixture.createRandomLinkOf(ownerId = ownerId)
            val previewBaseUrl = RandomFixture.randomPreviewBaseUrl()
            val previewEnvironment = RandomFixture.randomPreviewEnvironment()

            When("링크 수정을") {
                val folderId = RandomFixture.randomId()
                val url = RandomFixture.randomUrl()
                val title = RandomFixture.randomSentenceWithMax(300)
                val summary = RandomFixture.randomSentenceWithMax(1_000)
                val memo = RandomFixture.randomSentenceWithMax(1_000)
                val tags = RandomFixture.randomSentenceList()
                val thumbnailUrl =
                    RandomFixture.randomPreviewUrl(
                        baseUrl = previewBaseUrl,
                        environment = previewEnvironment,
                    )
                val sourceType =
                    SourceType.entries
                        .first { it != link.sourceType }

                val actual =
                    link.update(
                        folderId = folderId,
                        url = url,
                        title = title,
                        summary = summary,
                        memo = memo,
                        tags = tags,
                        thumbnailUrl = thumbnailUrl,
                        sourceType = sourceType,
                        previewPublicBaseUrl = previewBaseUrl,
                        previewEnvironment = previewEnvironment,
                    )

                Then("성공한다") {
                    actual.id shouldBe link.id
                    actual.ownerId shouldBe link.ownerId
                    actual.folderId shouldBe folderId
                    actual.url shouldBe url
                    actual.title shouldBe title
                    actual.summary shouldBe summary
                    actual.memo shouldBe memo
                    actual.tags shouldBe tags.distinct()
                    actual.thumbnailUrl shouldBe thumbnailUrl
                    actual.sourceType shouldBe sourceType
                }
            }

            When("중복 태그로 링크를 수정하면") {
                val folderId = RandomFixture.randomId()
                val url = RandomFixture.randomUrl()
                val title = RandomFixture.randomSentenceWithMax(300)
                val summary = RandomFixture.randomSentenceWithMax(1_000)
                val memo = RandomFixture.randomSentenceWithMax(1_000)
                val firstTag = "${RandomFixture.randomSentenceWithMax(10)}-${RandomFixture.randomId()}"
                val secondTag = "${RandomFixture.randomSentenceWithMax(10)}-${RandomFixture.randomId()}"
                val thirdTag = "${RandomFixture.randomSentenceWithMax(10)}-${RandomFixture.randomId()}"
                val duplicatedTags = listOf(firstTag, secondTag, firstTag, thirdTag, secondTag)
                val thumbnailUrl = link.thumbnailUrl
                val sourceType =
                    SourceType.entries
                        .first { it != link.sourceType }

                val actual =
                    link.update(
                        folderId = folderId,
                        url = url,
                        title = title,
                        summary = summary,
                        memo = memo,
                        tags = duplicatedTags,
                        thumbnailUrl = thumbnailUrl,
                        sourceType = sourceType,
                        previewPublicBaseUrl = previewBaseUrl,
                        previewEnvironment = previewEnvironment,
                    )

                Then("처음 등장한 순서대로 중복 태그를 제거한다") {
                    actual.tags shouldBe listOf(firstTag, secondTag, thirdTag)
                }
            }

            When("수정 URL이 공백이면") {
                val update = {
                    link.update(
                        folderId = link.folderId,
                        url = "",
                        title = RandomFixture.randomSentenceWithMax(300),
                        summary = RandomFixture.randomSentenceWithMax(1_000),
                        memo = RandomFixture.randomSentenceWithMax(1_000),
                        tags = RandomFixture.randomSentenceList(),
                        thumbnailUrl = link.thumbnailUrl,
                        sourceType = link.sourceType,
                        previewPublicBaseUrl = previewBaseUrl,
                        previewEnvironment = previewEnvironment,
                    )
                }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_URL_BLANK.message) {
                        update()
                    }
                }
            }
        }

        Given("수정할 링크") {
            val link = LinkFixture.createRandomLinkOf(ownerId = RandomFixture.randomId())
            val previewBaseUrl = RandomFixture.randomPreviewBaseUrl()
            val previewEnvironment = RandomFixture.randomPreviewEnvironment()

            fun updateTitle(title: String): Link =
                link.update(
                    folderId = link.folderId,
                    url = link.url,
                    title = title,
                    summary = link.summary,
                    memo = link.memo,
                    tags = link.tags,
                    thumbnailUrl = link.thumbnailUrl,
                    sourceType = link.sourceType,
                    previewPublicBaseUrl = previewBaseUrl,
                    previewEnvironment = previewEnvironment,
                )

            When("다른 제목으로 수정하면") {
                val title = " ${RandomFixture.randomUuid()} "
                val updated = updateTitle(title)

                Then("새 제목을 그대로 담고 다른 입력값을 유지한다") {
                    updated.title shouldBe title
                    updated.folderId shouldBe link.folderId
                    updated.url shouldBe link.url
                    updated.summary shouldBe link.summary
                    updated.memo shouldBe link.memo
                    updated.tags shouldBe link.tags
                    updated.thumbnailUrl shouldBe link.thumbnailUrl
                    updated.sourceType shouldBe link.sourceType
                }
            }

            When("제목이 빈 문자열이면") {
                val update = { updateTitle("") }

                Then("빈 제목 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_TITLE_BLANK.message) { update() }
                }
            }

            When("제목이 공백 문자만 있으면") {
                val update = { updateTitle(" \t\n") }

                Then("빈 제목 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_TITLE_BLANK.message) { update() }
                }
            }

            When("제목이 최대 길이인 300자이면") {
                val title = RandomFixture.randomFixedSentence(300)
                val updated = updateTitle(title)

                Then("제목을 그대로 담는다") {
                    updated.title shouldBe title
                }
            }

            When("제목이 최대 길이를 1자 넘으면") {
                val title = RandomFixture.randomFixedSentence(301)
                val update = { updateTitle(title) }

                Then("제목 길이 초과 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_TITLE_OVER_MAX.message) { update() }
                }
            }

            When("제목만 달라지면") {
                val updated = updateTitle(RandomFixture.randomUuid())

                Then("부분 수정 필드가 다르다고 판단한다") {
                    updated.hasSamePatchFieldsAs(link) shouldBe false
                }
            }

            When("같은 제목을 다시 적용하면") {
                val updated = updateTitle(link.title)

                Then("부분 수정 필드가 같다고 판단한다") {
                    updated.hasSamePatchFieldsAs(link) shouldBe true
                }
            }
        }

        Given("제목·메모·태그가 있는 링크") {
            val link =
                LinkFixture.createRandomLinkOf(
                    ownerId = RandomFixture.randomId(),
                    memo = RandomFixture.randomUuid(),
                    tags = listOf(RandomFixture.randomUuid()),
                )
            val previewBaseUrl = RandomFixture.randomPreviewBaseUrl()
            val previewEnvironment = RandomFixture.randomPreviewEnvironment()

            fun patch(
                title: String? = null,
                memo: String? = null,
                tags: List<String>? = null,
            ): Link =
                link.patch(
                    folderId = link.folderId,
                    title = title,
                    memo = memo,
                    tags = tags,
                    targetIsPublic = false,
                    previewPublicBaseUrl = previewBaseUrl,
                    previewEnvironment = previewEnvironment,
                )

            When("제목·메모·태그가 모두 null이면") {
                val patched = patch()

                Then("제목·메모·태그를 유지한다") {
                    patched.title shouldBe link.title
                    patched.memo shouldBe link.memo
                    patched.tags shouldBe link.tags
                }
            }

            When("새 제목·메모·태그로 부분 수정하면") {
                val title = " ${RandomFixture.randomUuid()} "
                val memo = RandomFixture.randomUuid()
                val tags = listOf(RandomFixture.randomUuid())
                val patched = patch(title = title, memo = memo, tags = tags)

                Then("제목·메모·태그를 새 값으로 바꾼다") {
                    patched.title shouldBe title
                    patched.memo shouldBe memo
                    patched.tags shouldBe tags
                }
            }

            When("메모를 빈 문자열로 부분 수정하면") {
                val patched = patch(memo = "")

                Then("메모를 지운다") {
                    patched.memo shouldBe null
                }
            }

            When("태그를 빈 목록으로 부분 수정하면") {
                val patched = patch(tags = emptyList())

                Then("태그를 모두 지운다") {
                    patched.tags shouldBe emptyList()
                }
            }

            When("제목을 빈 문자열로 부분 수정하면") {
                val patchWithEmptyTitle = { patch(title = "") }

                Then("빈 제목 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_TITLE_BLANK.message,
                    ) { patchWithEmptyTitle() }
                }
            }
        }

        Given("가져온 링크를 만들 때") {
            val ownerId = RandomFixture.randomId()
            val folderId = RandomFixture.randomId()
            val url = RandomFixture.randomUrl()
            val title = RandomFixture.randomSentenceWithMax(300)
            val createdAt = RandomFixture.randomPastInstant()

            When("유효하면") {
                val link =
                    Link.createImported(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = url,
                        title = title,
                        createdAt = createdAt,
                    )

                Then("sourceType=IMPORT, status=C, createdAt·updatedAt이 주어진 시각, 주어진 폴더") {
                    link.sourceType shouldBe SourceType.IMPORT
                    link.status shouldBe LinkStatus.C
                    link.createdAt shouldBe createdAt
                    link.updatedAt shouldBe createdAt
                    link.folderId shouldBe folderId
                    link.ownerId shouldBe ownerId
                    link.url shouldBe url
                    link.title shouldBe title
                }
            }
        }

        Given("요청으로 링크를 만들 때") {
            val previewBaseUrl = RandomFixture.randomPreviewBaseUrl()
            val previewEnvironment = RandomFixture.randomPreviewEnvironment()

            fun createFromRequest(sourceType: SourceType): Link =
                Link.createFromRequest(
                    ownerId = RandomFixture.randomId(),
                    folderId = null,
                    url = RandomFixture.randomUrl(),
                    title = RandomFixture.randomSentenceWithMax(300),
                    summary = null,
                    memo = null,
                    tags = emptyList(),
                    thumbnailUrl = null,
                    faviconUrl = null,
                    isVideo = false,
                    sourceType = sourceType,
                    status = LinkStatus.C,
                    previewPublicBaseUrl = previewBaseUrl,
                    previewEnvironment = previewEnvironment,
                )

            When("sourceType이 IMPORT면") {
                val create = { createFromRequest(SourceType.IMPORT) }

                Then("예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_SOURCE_TYPE_NOT_ALLOWED.message) {
                        create()
                    }
                }
            }

            When("sourceType이 INPUT·QR·COPY면") {
                val links = listOf(SourceType.INPUT, SourceType.QR, SourceType.COPY).map(::createFromRequest)

                Then("링크가 만들어진다") {
                    links.map { it.sourceType } shouldBe listOf(SourceType.INPUT, SourceType.QR, SourceType.COPY)
                }
            }
        }

        Given("sourceType=IMPORT인 링크") {
            val link = LinkFixture.createImportedLinkOf(ownerId = RandomFixture.randomId())
            val previewBaseUrl = RandomFixture.randomPreviewBaseUrl()
            val previewEnvironment = RandomFixture.randomPreviewEnvironment()

            When("sourceType=IMPORT로 수정하면") {
                val updated =
                    link.update(
                        folderId = link.folderId,
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        summary = null,
                        memo = RandomFixture.randomSentenceWithMax(100),
                        tags = emptyList(),
                        thumbnailUrl = null,
                        sourceType = SourceType.IMPORT,
                        previewPublicBaseUrl = previewBaseUrl,
                        previewEnvironment = previewEnvironment,
                    )

                Then("IMPORT가 유지된다") {
                    updated.sourceType shouldBe SourceType.IMPORT
                }
            }
        }

        Given("미리보기를 채울 링크") {
            val ownerId = RandomFixture.randomId()
            val thumbnailUrl = RandomFixture.randomUrl()
            val faviconUrl = RandomFixture.randomUrl()

            When("썸네일·파비콘이 둘 다 비었으면") {
                val link = LinkFixture.createImportedLinkOf(ownerId = ownerId)
                val filled = link.fillPreview(thumbnailUrl = thumbnailUrl, faviconUrl = faviconUrl, isVideo = true)

                Then("thumbnailUrl·faviconUrl·isVideo가 채워지고 제목은 그대로") {
                    filled.thumbnailUrl shouldBe thumbnailUrl
                    filled.faviconUrl shouldBe faviconUrl
                    filled.isVideo shouldBe true
                    filled.title shouldBe link.title
                    filled.id shouldBe link.id
                    filled.createdAt shouldBe link.createdAt
                }
            }

            When("썸네일이 이미 있으면") {
                val link =
                    LinkFixture.createRandomLinkOf(
                        ownerId = ownerId,
                        thumbnailUrl = RandomFixture.randomUrl(),
                        faviconUrl = null,
                    )
                val filled = link.fillPreview(thumbnailUrl = thumbnailUrl, faviconUrl = faviconUrl, isVideo = true)

                Then("링크가 바뀌지 않는다") {
                    filled shouldBe link
                }
            }

            When("파비콘이 이미 있으면") {
                val link =
                    LinkFixture.createRandomLinkOf(
                        ownerId = ownerId,
                        thumbnailUrl = null,
                        faviconUrl = RandomFixture.randomUrl(),
                    )
                val filled = link.fillPreview(thumbnailUrl = thumbnailUrl, faviconUrl = faviconUrl, isVideo = true)

                Then("링크가 바뀌지 않는다") {
                    filled shouldBe link
                }
            }
        }

        Given("가져올 때 url·title과 비교할 링크") {
            val ownerId = RandomFixture.randomId()
            val importedUrl = RandomFixture.randomUrl()
            val importedTitle = RandomFixture.randomSentenceWithMax(200)

            fun linkOf(
                url: String = importedUrl,
                title: String = importedTitle,
                memo: String? = null,
                tags: List<String> = emptyList(),
            ): Link =
                LinkFixture.createRandomLinkOf(ownerId = ownerId, url = url, title = title, memo = memo, tags = tags)

            When("url이나 title이 다르면") {
                val urlChanged =
                    linkOf(
                        url = RandomFixture.randomUrl(),
                    ).isEditedFrom(url = importedUrl, title = importedTitle)
                val titleChanged =
                    linkOf(
                        title = "$importedTitle ${RandomFixture.randomId()}",
                    ).isEditedFrom(url = importedUrl, title = importedTitle)

                Then("true") {
                    urlChanged shouldBe true
                    titleChanged shouldBe true
                }
            }

            When("url·title이 같고 memo·tags만 있으면") {
                val edited =
                    linkOf(
                        memo = RandomFixture.randomSentenceWithMax(100),
                        tags = listOf("tag-${RandomFixture.randomId()}"),
                    ).isEditedFrom(url = importedUrl, title = importedTitle)

                Then("false") {
                    edited shouldBe false
                }
            }

            When("즐겨찾기·폴더·썸네일·AI 요약만 다르면") {
                val current =
                    LinkFixture.createRandomLinkOf(
                        ownerId = ownerId,
                        folderId = RandomFixture.randomId(),
                        url = importedUrl,
                        title = importedTitle,
                        summary = RandomFixture.randomSentenceWithMax(100),
                        tags = emptyList(),
                        thumbnailUrl = RandomFixture.randomUrl(),
                        faviconUrl = RandomFixture.randomUrl(),
                        favoriteAt = RandomFixture.randomPastInstant(),
                    )
                val edited = current.isEditedFrom(url = importedUrl, title = importedTitle)

                Then("false") {
                    edited shouldBe false
                }
            }
        }

        Given("사용자가 넣는 memo·tags 상태가 다른 링크") {
            val ownerId = RandomFixture.randomId()

            When("memo가 있으면") {
                val hasUserContent =
                    LinkFixture
                        .createRandomLinkOf(
                            ownerId = ownerId,
                            memo = RandomFixture.randomSentenceWithMax(100),
                            tags = emptyList(),
                        ).hasUserContent()

                Then("true") {
                    hasUserContent shouldBe true
                }
            }

            When("tags가 있으면") {
                val hasUserContent =
                    LinkFixture
                        .createRandomLinkOf(
                            ownerId = ownerId,
                            memo = null,
                            tags = listOf("tag-${RandomFixture.randomId()}"),
                        ).hasUserContent()

                Then("true") {
                    hasUserContent shouldBe true
                }
            }

            When("memo·tags가 둘 다 비었으면") {
                val hasUserContent =
                    LinkFixture
                        .createRandomLinkOf(
                            ownerId = ownerId,
                            memo = "",
                            tags = emptyList(),
                        ).hasUserContent()

                Then("false") {
                    hasUserContent shouldBe false
                }
            }
        }

        Given("미리보기 상태가 다른 링크") {
            val ownerId = RandomFixture.randomId()

            When("썸네일이 있으면") {
                val hasPreview =
                    LinkFixture
                        .createRandomLinkOf(
                            ownerId = ownerId,
                            thumbnailUrl = RandomFixture.randomUrl(),
                            faviconUrl = null,
                        ).hasPreview

                Then("true") {
                    hasPreview shouldBe true
                }
            }

            When("파비콘만 있으면") {
                val hasPreview =
                    LinkFixture
                        .createRandomLinkOf(
                            ownerId = ownerId,
                            thumbnailUrl = null,
                            faviconUrl = RandomFixture.randomUrl(),
                        ).hasPreview

                Then("true") {
                    hasPreview shouldBe true
                }
            }

            When("둘 다 없으면") {
                val hasPreview =
                    LinkFixture
                        .createRandomLinkOf(
                            ownerId = ownerId,
                            thumbnailUrl = null,
                            faviconUrl = null,
                        ).hasPreview

                Then("false") {
                    hasPreview shouldBe false
                }
            }
        }

        Given("링크") {
            val link = LinkFixture.createRandomLinkOf(ownerId = RandomFixture.randomId())

            When("같은 URL과 비교하면") {
                val hasUrl = link.hasUrl(link.url)

                Then("참이다") {
                    hasUrl shouldBe true
                }
            }

            When("다른 URL과 비교하면") {
                val hasUrl = link.hasUrl("${link.url}/${RandomFixture.randomId()}")

                Then("거짓이다") {
                    hasUrl shouldBe false
                }
            }
        }

        Given("링크 소유자와 AI 시작 시점의 folderId") {
            val ownerId = RandomFixture.randomId()
            val startedFolderId = RandomFixture.randomLong(1, Long.MAX_VALUE - 1)
            val link =
                LinkFixture.createRandomLinkOf(
                    ownerId = ownerId,
                    folderId = startedFolderId,
                    thumbnailUrl = null,
                )
            When("소유자를 비교하면") {
                Then("true다") { link.isOwnedBy(ownerId) shouldBe true }
            }
            When("다른 사용자를 비교하면") {
                Then("false다") { link.isOwnedBy(RandomFixture.randomId()) shouldBe false }
            }
            When("현재 folderId가 시작과 같으면") {
                Then("폴더가 바뀌지 않았다") { link.hasFolderChangedSince(startedFolderId) shouldBe false }
            }
            When("다른 폴더로 옮겨졌으면") {
                val moved = LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = startedFolderId + 1)
                Then("폴더가 바뀌었다") { moved.hasFolderChangedSince(startedFolderId) shouldBe true }
            }
            When("폴더에서 빠졌으면") {
                val detached = LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = null)
                Then("폴더가 바뀌었다") { detached.hasFolderChangedSince(startedFolderId) shouldBe true }
            }
            When("시작 시 폴더가 없었고 폴더에 들어갔으면") {
                Then("폴더가 바뀌었다") { link.hasFolderChangedSince(null) shouldBe true }
            }
            When("시작 시 폴더가 없었고 지금도 없으면") {
                val detached = LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = null)
                Then("폴더가 바뀌지 않았다") { detached.hasFolderChangedSince(null) shouldBe false }
            }
        }

        Given("가이드 링크 값") {
            When("가이드 링크를 생성하면") {
                val ownerId = RandomFixture.randomId()
                val folderId = RandomFixture.randomId()
                val url = RandomFixture.randomUrl()
                val title = RandomFixture.randomSentenceWithMax(100)
                val tags = RandomFixture.randomSentenceList(maxSize = 3)
                val thumbnail = RandomFixture.randomUrl()
                val isVideo = RandomFixture.randomInt(0, 1) == 1
                val now = RandomFixture.randomPastInstant()
                val link =
                    Link.createGuide(
                        ownerId = ownerId,
                        folderId = folderId,
                        url = url,
                        title = title,
                        tags = tags,
                        thumbnailUrl = thumbnail,
                        faviconUrl = null,
                        isVideo = isVideo,
                        now = now,
                    )
                Then("지정 데이터와 일반 링크 초기 상태를 보존한다") {
                    link.ownerId shouldBe ownerId
                    link.folderId shouldBe folderId
                    link.url shouldBe url
                    link.title shouldBe title
                    link.tags shouldBe tags.distinct()
                    link.thumbnailUrl shouldBe thumbnail
                    link.faviconUrl shouldBe null
                    link.isVideo shouldBe isVideo
                    link.sourceType shouldBe SourceType.INPUT
                    link.status shouldBe LinkStatus.C
                    link.createdAt shouldBe now
                    link.updatedAt shouldBe now
                    link.summary shouldBe null
                    link.memo shouldBe null
                    link.favoriteAt shouldBe null
                }
            }
        }
    })
