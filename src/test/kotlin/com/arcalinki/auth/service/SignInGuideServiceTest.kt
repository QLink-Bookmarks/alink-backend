package com.arcalinki.auth.service

import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.auth.domain.AuthProvider
import com.arcalinki.auth.domain.AuthProviderType
import com.arcalinki.auth.dto.AuthPlatform
import com.arcalinki.auth.dto.SignInRequest
import com.arcalinki.auth.repository.AuthProviderRepository
import com.arcalinki.auth.repository.RefreshTokenRepository
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.guide.domain.GuideDefinition
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.domain.SourceType
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.linkcontent.domain.ContentStatus
import com.arcalinki.linkcontent.repository.LinkContentRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.FakeAuthResourceClient
import com.arcalinki.support.fixture.FakeLinkContentSyncClient
import com.arcalinki.support.fixture.FakeLinkPreviewSyncClient
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.core.test.TestType
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

private const val EXPECTED_GUIDE_THUMBNAIL_URL =
    "https://images.archivelink.app/dev-preview-888a164807359e5c27ece15b8afd3242641aa822a78b50c1aaf1762e72b37a35.png"

private val EXPECTED_GUIDE_TEXT =
    """
    흩어진 북마크를 편리하게, 액션으로 이어지는 저장, 편리한 검색까지.
    북마크 아카이브 서비스 ArcaLinki의 팁 페이지입니다.
    문의사항 및 피드백 : 앱 내 설정 > 피드백

    이메일 문의 : [email protected]

    </aside>

    앱스토어 : https://apps.apple.com/kr/app/%EC%97%90%EC%9D%B4%EB%A7%81%ED%81%AC-alink-ai%EA%B0%80-%EB%8F%84%EC%99%80%EC%A3%BC%EB%8A%94-%EB%B6%81%EB%A7%88%ED%81%AC-%EC%95%84%EC%B9%B4%EC%9D%B4%EB%B8%8C/id6788230955

    웹 바로가기 : https://archivelink.app/

    문서를 클릭하면 더 자세히 볼 수 있어요

    가이드북
    """.trimIndent()

class SignInGuideServiceTest :
    BaseServiceTest({
        val service = koinGet<SignInService>()
        val users = koinGet<UserRepository>()
        val providers = koinGet<AuthProviderRepository>()
        val tokens = koinGet<RefreshTokenRepository>()
        val folders = koinGet<FolderRepository>()
        val links = koinGet<LinkRepository>()
        val contents = koinGet<LinkContentRepository>()
        val aiJobs = koinGet<AiJobRepository>()
        val auth = koinGet<FakeAuthResourceClient>()
        val preview = koinGet<FakeLinkPreviewSyncClient>()
        val content = koinGet<FakeLinkContentSyncClient>()
        lateinit var providerId: String
        lateinit var request: SignInRequest

        beforeTest {
            if (it.type != TestType.Test) return@beforeTest
            auth.reset()
            preview.reset()
            content.reset()
            providerId = "guide-${RandomFixture.randomId()}"
            auth.providerId = providerId
            request =
                SignInRequest(
                    provider = "kakao",
                    token = RandomFixture.randomSentenceWithMax(50),
                    platform = AuthPlatform.NATIVE,
                )
        }

        Given("새로 가입하는 소셜 사용자") {
            When("처음 로그인하면") {
                val signIn = suspend { service.signIn(request) }
                Then("비공개 가이드 폴더에 공식 가이드 링크 한 개와 수집 완료 본문을 저장한다") {
                    val pendingCount = contents.countPending()
                    val refreshToken =
                        signIn()
                            .response.refreshToken
                            .shouldNotBeNull()
                    val provider =
                        providers
                            .findByProvider(
                                providerType = AuthProviderType.KAKAO,
                                providerId = providerId,
                            ).shouldNotBeNull()
                    users
                        .findById(provider.userId)
                        .shouldNotBeNull()
                    tokens
                        .findByToken(refreshToken)
                        .shouldNotBeNull()
                        .userId shouldBe provider.userId
                    val folder =
                        folders
                            .findAllByOwnerId(provider.userId)
                            .single()
                    folder.name shouldBe "ArcaLinki Tips"
                    folder.emoji shouldBe "💡"
                    folder.sharedAt shouldBe null
                    val link =
                        links
                            .findAllByFolderIds(
                                listOf(
                                    folder.id
                                        .shouldNotBeNull(),
                                ),
                            ).single()
                    val linkId =
                        link.id
                            .shouldNotBeNull()
                    link.ownerId shouldBe provider.userId
                    link.title shouldBe "ArcaLinki Tips 공개 폴더"
                    link.url shouldBe "https://archivelink.app/folders/64"
                    link.tags shouldBe listOf("ArcaLinki Tips")
                    link.sourceType shouldBe SourceType.INPUT
                    link.status shouldBe LinkStatus.C
                    link.thumbnailUrl shouldBe EXPECTED_GUIDE_THUMBNAIL_URL
                    link.faviconUrl shouldBe null
                    link.isVideo shouldBe false

                    val savedContent =
                        contents
                            .findByLinkId(linkId)
                            .shouldNotBeNull()
                    savedContent.sourceUrl shouldBe link.url
                    savedContent.status shouldBe ContentStatus.COLLECTED
                    savedContent.excerpt
                        .shouldNotBeNull()
                    savedContent.collectedAt shouldBe link.createdAt
                    val savedPage =
                        savedContent.page
                            .shouldNotBeNull()
                    savedPage.text shouldBe EXPECTED_GUIDE_TEXT
                    savedPage.title shouldBe link.title
                    savedPage.siteName shouldBe "ArcaLinki"
                    savedPage.author shouldBe null
                    savedPage.publishedAt shouldBe null
                    savedPage.canonicalUrl shouldBe link.url
                    savedPage.finalUrl shouldBe link.url
                    savedPage.language shouldBe "ko"
                    savedPage.isTruncated shouldBe false

                    GuideDefinition.entries.size shouldBe 1
                    contents.countPending() shouldBe pendingCount
                    aiJobs.findAllByLinkId(linkId) shouldBe emptyList()
                    preview.calls.size shouldBe 0
                    content.calls.size shouldBe 0
                }
            }
            When("같은 사용자가 다시 로그인하면") {
                val signIn = suspend { service.signIn(request) }
                Then("기존 폴더와 링크를 다시 생성하지 않는다") {
                    signIn()
                    val provider =
                        providers
                            .findByProvider(
                                providerType = AuthProviderType.KAKAO,
                                providerId = providerId,
                            ).shouldNotBeNull()
                    val before =
                        folders
                            .findAllByOwnerId(provider.userId)
                            .single()
                    val folderId =
                        before.id
                            .shouldNotBeNull()
                    val ids =
                        links
                            .findAllByFolderIds(listOf(folderId))
                            .map { it.id }
                    val refreshToken =
                        signIn()
                            .response.refreshToken
                            .shouldNotBeNull()
                    folders
                        .findAllByOwnerId(provider.userId)
                        .map { it.id } shouldBe listOf(folderId)
                    links
                        .findAllByFolderIds(listOf(folderId))
                        .map { it.id } shouldBe ids
                    tokens
                        .findByToken(refreshToken)
                        .shouldNotBeNull()
                }
            }
        }
        Given("가이드 폴더가 없는 기존 사용자") {
            var existingUserId = 0L
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                existingUserId =
                    users
                        .insert(UserFixture.createRandomValidUser())
                        .id
                        .shouldNotBeNull()
                providers.insert(
                    AuthProvider(
                        userId = existingUserId,
                        providerType = AuthProviderType.KAKAO,
                        providerId = providerId,
                    ),
                )
            }
            When("로그인하면") {
                val signIn = suspend { service.signIn(request) }
                Then("가이드를 소급 생성하지 않는다") {
                    val refreshToken =
                        signIn()
                            .response.refreshToken
                            .shouldNotBeNull()
                    folders.findAllByOwnerId(existingUserId) shouldBe emptyList()
                    links.findAllUrlsByOwnerId(existingUserId) shouldBe emptyList()
                    tokens
                        .findByToken(refreshToken)
                        .shouldNotBeNull()
                        .userId shouldBe existingUserId
                }
            }
        }
    })
