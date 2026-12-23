package com.arcalinki.link.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.dto.LinkDetailActionQuery
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.domain.AiFailureReason
import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.domain.AiProvider
import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkAccess
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.dto.AiFailureResponse
import com.arcalinki.link.dto.LinkContentResponse
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.service.GetLinksService
import com.arcalinki.linkcontent.domain.ContentFailureCode
import com.arcalinki.linkcontent.domain.ContentStatus
import com.arcalinki.linkcontent.repository.LinkContentRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkContentFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.withPublication
import com.arcalinki.support.getMemberLinkDetail
import com.arcalinki.support.getMemberLinks
import com.arcalinki.support.getPublicLinks
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import java.time.LocalTime
import kotlin.time.Clock
import kotlin.time.toKotlinInstant

class GetLinkDetailServiceTest :
    BaseServiceTest({
        val getLinkDetailService = koinGet<GetLinkDetailService>()
        val getPublicFolderLinksService = koinGet<GetLinksService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val folderMemberRepository = koinGet<FolderMemberRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val aiProviderRepository = koinGet<AiProviderRepository>()
        val availableModelRepository = koinGet<AvailableModelRepository>()
        val aiJobRepository = koinGet<AiJobRepository>()
        val userProviderRepository = koinGet<UserProviderRepository>()
        val linkContentRepository = koinGet<LinkContentRepository>()

        suspend fun modelFixture(): AvailableModel {
            val provider =
                AiFixture
                    .createRandomValidAiProvider(type = AiProviderType.CLAUDE)
                    .let { aiProvider ->
                        aiProviderRepository.findByType(aiProvider.type)
                            ?: aiProviderRepository.insert(aiProvider)
                    }

            return availableModelRepository
                .findAllByProviderId(provider.id!!)
                .firstOrNull()
                ?: availableModelRepository.insert(AiFixture.createRandomAvailableModelOf(providerId = provider.id))
        }

        suspend fun pendingJobFor(
            link: Link,
            model: AvailableModel,
        ): AiJob {
            val key =
                userProviderRepository.insert(
                    AiFixture.createUserProviderOf(userId = link.ownerId, providerId = model.providerId),
                )
            return AiFixture.createPendingAiJobOf(link = link, userProviderId = key.id!!, modelId = model.id!!)
        }

        Given("공유 폴더의 AI 정리 링크") {
            val failureSearchKeyword = "aiFailure"
            var ownerId = 0L
            var memberId = 0L
            lateinit var folder: Folder
            lateinit var requestModel: AvailableModel

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                memberId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                folder = folderRepository.insert(FolderFixture.createSharedFolderOf(ownerId))
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createOwnerMember(folderId = folder.id!!, userId = ownerId),
                )
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = folder.id!!, userId = memberId),
                )
                requestModel = modelFixture()
            }

            mapOf(
                AiFailureDetail.PROVIDER_RATE_LIMITED to AiFailureReason.REQUEST_REJECTED,
                AiFailureDetail.APP_DAILY_LIMIT_REACHED to AiFailureReason.APP_DAILY_LIMIT,
                AiFailureDetail.MODEL_INACTIVE to AiFailureReason.APP_MODEL_UNAVAILABLE,
                null to AiFailureReason.LEGACY,
            ).forEach { (detail, reason) ->
                When("마지막 작업의 실패 사유가 $detail 이면") {
                    lateinit var link: Link

                    beforeTest {
                        if (it.type != TestType.Test) return@beforeTest
                        link =
                            linkRepository.insert(
                                LinkFixture.createRandomLinkOf(
                                    ownerId = ownerId,
                                    folderId = folder.id,
                                    title = "$failureSearchKeyword ${RandomFixture.randomSentenceWithMax(50)}",
                                    status = LinkStatus.F,
                                ),
                            )
                        val pending = pendingJobFor(link = link, model = requestModel)
                        val job =
                            aiJobRepository.insert(
                                detail?.let {
                                    pending.fail(
                                        completedAt =
                                            Clock.System
                                                .now(),
                                        reasonDetail = it,
                                    )
                                }
                                    ?: pending,
                            )
                        linkRepository.updateAiStatus(linkId = link.id!!, status = LinkStatus.F, lastAiJobId = job.id!!)
                        aiJobRepository.insert(
                            AiFixture.createPendingAiJobOf(
                                link = link,
                                userProviderId = job.userProviderId,
                                modelId = requestModel.id!!,
                            ),
                        )
                    }

                    Then("소유자와 멤버에게 마지막 반영 작업의 대분류와 제공자 ID가 보인다") {
                        val expected = AiFailureResponse(reason = reason, providerId = requestModel.providerId)
                        val ownerDetail = getLinkDetailService.getMemberLinkDetail(ownerId, link.id!!)
                        val memberDetail = getLinkDetailService.getMemberLinkDetail(memberId, link.id!!)

                        ownerDetail.aiFailure shouldBe expected
                        memberDetail.aiFailure shouldBe expected
                        val failureJson =
                            Json
                                .encodeToJsonElement(ownerDetail)
                                .jsonObject
                                .getValue("aiFailure")
                                .jsonObject
                        failureJson.keys shouldBe setOf("reason", "providerId")
                    }

                    Then("소유자의 전체 목록과 멤버의 폴더 검색에 상세와 같은 실패 정보가 보인다") {
                        val ownerList =
                            getPublicFolderLinksService
                                .getMemberLinks(
                                    loginId = ownerId,
                                    query = null,
                                    folderId = null,
                                    scrollRequest = ScrollRequest(),
                                ).contents
                                .single()
                        val memberSearch =
                            getPublicFolderLinksService
                                .getMemberLinks(
                                    loginId = memberId,
                                    query = failureSearchKeyword,
                                    folderId = folder.id,
                                    scrollRequest = ScrollRequest(),
                                ).contents
                                .single()
                        val expected = AiFailureResponse(reason = reason, providerId = requestModel.providerId)
                        val detail = getLinkDetailService.getMemberLinkDetail(ownerId, link.id!!)

                        ownerList.id shouldBe link.id
                        memberSearch.id shouldBe link.id
                        ownerList.aiFailure shouldBe expected
                        memberSearch.aiFailure shouldBe detail.aiFailure
                    }
                }
            }

            When("실패한 링크가 작업을 가리키지 않으면") {
                lateinit var link: Link

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    link =
                        linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, status = LinkStatus.F))
                }

                Then("LEGACY와 null 제공자 ID가 보인다") {
                    val detail = getLinkDetailService.getMemberLinkDetail(ownerId, link.id!!)

                    detail.aiFailure shouldBe AiFailureResponse(reason = AiFailureReason.LEGACY, providerId = null)
                    detail.workModel shouldBe null
                }

                Then("목록 항목에 LEGACY와 null 제공자 ID가 보인다") {
                    val item =
                        getPublicFolderLinksService
                            .getMemberLinks(
                                loginId = ownerId,
                                query = null,
                                folderId = null,
                                scrollRequest = ScrollRequest(),
                            ).contents
                            .single()

                    item.id shouldBe link.id
                    item.aiFailure shouldBe AiFailureResponse(reason = AiFailureReason.LEGACY, providerId = null)
                }
            }

            When("실패·성공·진행 중 작업을 가리키는 링크와 직접 추가한 링크를 조회하면") {
                lateinit var expectedModels: Map<Long, String?>

                beforeTest {
                    if (it.type != TestType.Test) return@beforeTest
                    val providerId = requestModel.providerId
                    val modelId = requestModel.id!!
                    val responseModel =
                        availableModelRepository.insert(
                            AiFixture.createRandomAvailableModelOf(
                                providerId = providerId,
                                priority =
                                    requestModel.priority + 1,
                            ),
                        )
                    val key =
                        userProviderRepository.insert(
                            AiFixture.createUserProviderOf(userId = ownerId, providerId = providerId),
                        )
                    val statuses = listOf(LinkStatus.F, LinkStatus.A, LinkStatus.G, LinkStatus.C)
                    expectedModels =
                        statuses.associate { status ->
                            val link =
                                linkRepository.insert(
                                    LinkFixture.createRandomLinkOf(ownerId = ownerId, status = status),
                                )
                            val linkId = link.id!!
                            if (status != LinkStatus.C) {
                                val pending =
                                    AiFixture.createPendingAiJobOf(
                                        link = link,
                                        userProviderId = key.id!!,
                                        modelId = modelId,
                                    )
                                val now =
                                    Clock.System
                                        .now()
                                val job =
                                    when (status) {
                                        LinkStatus.F -> {
                                            pending.fail(
                                                completedAt = now,
                                                reasonDetail = AiFailureDetail.PROVIDER_RATE_LIMITED,
                                            )
                                        }

                                        LinkStatus.A -> {
                                            pending.complete(
                                                responseModelId = responseModel.id!!,
                                                response = RandomFixture.randomSentenceWithMax(100),
                                                completedAt = now,
                                            )
                                        }

                                        else -> {
                                            pending
                                        }
                                    }
                                val jobId =
                                    aiJobRepository
                                        .insert(job)
                                        .id!!
                                linkRepository.updateAiStatus(linkId = linkId, status = status, lastAiJobId = jobId)
                            }
                            linkId to
                                when (status) {
                                    LinkStatus.C -> null
                                    LinkStatus.A -> responseModel.model
                                    else -> requestModel.model
                                }
                        }
                }

                Then("목록과 상세의 모델 이름이 같고 실패 링크에만 실패 정보가 보인다") {
                    val list =
                        getPublicFolderLinksService.getMemberLinks(
                            loginId = ownerId,
                            query = null,
                            folderId = null,
                            order = null,
                            scrollRequest = ScrollRequest(),
                        )
                    list.contents
                        .associate { it.id to it.workModel } shouldBe expectedModels
                    val providerId = requestModel.providerId
                    val failure = AiFailureResponse(reason = AiFailureReason.REQUEST_REJECTED, providerId = providerId)
                    expectedModels.forEach { (id, model) ->
                        val detail = getLinkDetailService.getMemberLinkDetail(ownerId, id)
                        detail.workModel shouldBe model
                        detail.aiFailure shouldBe failure.takeIf { detail.status == LinkStatus.F }
                    }
                }

                Then("실패 상태가 아닌 목록 항목은 aiFailure를 null로 반환한다") {
                    val list =
                        getPublicFolderLinksService.getMemberLinks(
                            loginId = ownerId,
                            query = null,
                            folderId = null,
                            scrollRequest = ScrollRequest(),
                        )

                    val items =
                        list.contents
                            .filter { it.status != LinkStatus.F }
                    items
                        .map { it.status }
                        .toSet() shouldBe setOf(LinkStatus.A, LinkStatus.G, LinkStatus.C)
                    items.forEach { item ->
                        val stored =
                            linkRepository
                                .findById(item.id)
                                .shouldNotBeNull()
                        item.status shouldBe stored.status
                        Json
                            .encodeToJsonElement(item)
                            .jsonObject
                            .getValue("aiFailure") shouldBe JsonNull
                    }
                }
            }
        }

        Given("링크 상세 조회 서비스 테스트") {
            lateinit var user: User
            lateinit var otherUser: User
            lateinit var folder: Folder

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                folder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(user.id!!))
            }

            When("소유자가 본인 링크를 멤버 상세로 조회하면") {
                lateinit var ownedLink: Link

                beforeTest {
                    ownedLink =
                        linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!, folderId = folder.id))
                }

                Then("MEMBER와 소유자 여부를 반환한다") {
                    val stored =
                        linkRepository
                            .findById(ownedLink.id!!)
                            .shouldNotBeNull()
                    val detail =
                        getLinkDetailService
                            .getMemberLinkDetailOrNull(viewerId = user.id!!, linkId = stored.id!!)
                            .shouldNotBeNull()

                    detail.access shouldBe LinkAccess.MEMBER
                    detail.isOwner shouldBe true
                }
            }

            When("폴더와 할 일이 있는 본인 링크 상세 조회를") {
                val model = modelFixture()
                val link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = user.id!!,
                            folderId = folder.id,
                            status = LinkStatus.A,
                            thumbnailUrl = RandomFixture.randomPreviewUrl(),
                            faviconUrl = RandomFixture.randomPreviewUrl(kind = "favicon"),
                            isVideo = true,
                        ),
                    )
                val job = aiJobRepository.insert(pendingJobFor(link = link, model = model))
                linkRepository.updateAiStatus(linkId = link.id!!, status = LinkStatus.A, lastAiJobId = job.id!!)
                val otherLink =
                    linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                val actions =
                    listOf(
                        actionRepository.insert(
                            ActionFixture.createRandomActionOf(
                                linkId = link.id!!,
                                ownerId = user.id!!,
                                repeatUntil =
                                    RandomFixture
                                        .futureDateTime(30, java.util.concurrent.TimeUnit.DAYS)
                                        .toInstant()
                                        .toKotlinInstant(),
                                repeatDays = listOf(RepeatDay.FRI),
                                repeatTime = LocalTime.of(7, 30),
                                repeatTimezone =
                                    java.time.ZoneId
                                        .of("Asia/Seoul"),
                            ),
                        ),
                        actionRepository.insert(
                            ActionFixture.createRandomActionOf(
                                linkId = link.id,
                                ownerId = user.id!!,
                                completedAt =
                                    RandomFixture
                                        .randomDateTime()
                                        .toInstant()
                                        .toKotlinInstant(),
                            ),
                        ),
                    )
                actionRepository.insert(
                    ActionFixture.createRandomActionOf(
                        linkId = otherLink.id!!,
                        ownerId = user.id!!,
                    ),
                )
                val expectedFolderId = folder.id
                val expectedFolderName = folder.name
                val expectedFolderEmoji = folder.emoji
                val actual = getLinkDetailService.getMemberLinkDetail(user.id!!, link.id)

                Then("성공한다") {
                    actual.id shouldBe link.id
                    actual.url shouldBe link.url
                    actual.title shouldBe link.title
                    actual.thumbnailUrl shouldBe link.thumbnailUrl
                    actual.faviconUrl shouldBe link.faviconUrl
                    actual.isVideo shouldBe link.isVideo
                    actual.summary shouldBe link.summary
                    actual.tags shouldBe link.tags
                    actual.memo shouldBe link.memo
                    actual.sourceType shouldBe link.sourceType
                    actual.status shouldBe link.status
                    actual.createdAt shouldBe link.createdAt
                    actual.folderId shouldBe expectedFolderId
                    actual.folderName shouldBe expectedFolderName
                    actual.folderEmoji shouldBe expectedFolderEmoji
                    actual.workModel shouldBe model.model
                    actual.actions shouldContainExactly actions.map { it.toExpectedAction() }
                    actual.isFavorite shouldBe false
                    Json
                        .encodeToJsonElement(actual)
                        .jsonObject["isOwner"] shouldBe JsonPrimitive(true)
                }
            }

            When("바로가기로 지정된 본인 링크 상세 조회를") {
                val link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = user.id!!,
                            favoriteAt = RandomFixture.randomPastInstant(),
                        ),
                    )
                val actual = getLinkDetailService.getMemberLinkDetail(user.id!!, link.id!!)

                Then("isFavorite가 true로 조회된다") {
                    actual.id shouldBe link.id
                    actual.isFavorite shouldBe true
                }
            }

            When("폴더가 없는 본인 링크 상세 조회를") {
                val link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = user.id!!,
                        ),
                    )
                val actual = getLinkDetailService.getMemberLinkDetail(user.id!!, link.id!!)

                Then("폴더 정보 없이 성공한다") {
                    actual.id shouldBe link.id
                    actual.folderId shouldBe null
                    actual.folderName shouldBe null
                    actual.folderEmoji shouldBe null
                    actual.workModel shouldBe null
                    actual.actions shouldBe emptyList()
                }
            }

            When("없는 링크 상세 조회를") {
                val invalidLinkId = RandomFixture.randomId()
                val getDetail =
                    suspend {
                        getLinkDetailService.getPublicLinkDetail(invalidLinkId)
                    }

                Then("예외를 반환한다") {
                    getLinkDetailService.getMemberLinkDetailOrNull(
                        viewerId = user.id!!,
                        linkId = invalidLinkId,
                    ) shouldBe
                        null
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) {
                        getDetail()
                    }
                }
            }

            When("다른 사용자의 링크 상세 조회를") {
                val link: Link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = otherUser.id!!,
                        ),
                    )
                val getDetail =
                    suspend {
                        getLinkDetailService.getPublicLinkDetail(link.id!!)
                    }

                Then("예외를 반환한다") {
                    getLinkDetailService.getMemberLinkDetailOrNull(viewerId = user.id!!, linkId = link.id!!) shouldBe
                        null
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) {
                        getDetail()
                    }
                }
            }
        }

        Given("공유 폴더의 이미지가 있는 링크") {
            lateinit var member: User
            lateinit var outsider: User
            lateinit var sharedLink: Link
            lateinit var privateLink: Link
            var published = false

            beforeTest {
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                member = userRepository.insert(UserFixture.createRandomValidUser())
                outsider = userRepository.insert(UserFixture.createRandomValidUser())
                published = true
                val sharedFolder =
                    folderRepository.insert(
                        FolderFixture
                            .createSharedFolderOf(
                                owner.id!!,
                            ).withPublication(published),
                    )
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createOwnerMember(folderId = sharedFolder.id!!, userId = owner.id!!),
                )
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = sharedFolder.id!!, userId = member.id!!),
                )
                sharedLink =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = owner.id!!,
                            folderId = sharedFolder.id,
                            thumbnailUrl = RandomFixture.randomPreviewUrl(),
                            faviconUrl = RandomFixture.randomPreviewUrl(kind = "favicon"),
                            isVideo = true,
                            isPublic = published,
                        ),
                    )
                privateLink =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(ownerId = owner.id!!, folderId = sharedFolder.id),
                    )
            }

            When("멤버가 상세를 조회하면") {
                val linkId = sharedLink.id!!
                val response = getLinkDetailService.getMemberLinkDetail(member.id!!, linkId)

                Then("저장된 이미지 값이 보인다") {
                    val stored = linkRepository.findById(linkId)!!
                    response.thumbnailUrl shouldBe stored.thumbnailUrl
                    response.faviconUrl shouldBe stored.faviconUrl
                    response.isVideo shouldBe stored.isVideo
                    Json
                        .encodeToJsonElement(response)
                        .jsonObject["isOwner"] shouldBe JsonPrimitive(false)
                }
            }

            When("소유자가 공개 링크를 멤버 상세로 조회하면") {
                Then("MEMBER를 반환한다") {
                    val stored =
                        linkRepository
                            .findById(sharedLink.id!!)
                            .shouldNotBeNull()
                    val detail =
                        getLinkDetailService
                            .getMemberLinkDetailOrNull(viewerId = stored.ownerId, linkId = stored.id!!)
                            .shouldNotBeNull()

                    detail.access shouldBe LinkAccess.MEMBER
                    detail.isPublic shouldBe true
                }
            }

            When("공유 폴더 멤버가 다른 멤버가 저장한 링크를 조회하면") {
                lateinit var memberLink: Link

                beforeTest {
                    val writer = userRepository.insert(UserFixture.createRandomValidUser())
                    val folderId = sharedLink.folderId!!
                    folderMemberRepository.insertIfAbsent(
                        FolderMemberFixture.createMember(folderId = folderId, userId = writer.id!!),
                    )
                    memberLink =
                        linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = writer.id, folderId = folderId))
                }

                Then("MEMBER와 소유자가 아님을 반환한다") {
                    val stored =
                        linkRepository
                            .findById(memberLink.id!!)
                            .shouldNotBeNull()
                    val detail =
                        getLinkDetailService
                            .getMemberLinkDetailOrNull(viewerId = member.id!!, linkId = stored.id!!)
                            .shouldNotBeNull()

                    detail.access shouldBe LinkAccess.MEMBER
                    detail.isOwner shouldBe false
                }
            }

            When("비회원이 공개 링크를 멤버 상세로 조회하면") {
                Then("멤버 상세가 없다") {
                    getLinkDetailService.getMemberLinkDetailOrNull(
                        viewerId = outsider.id!!,
                        linkId = sharedLink.id!!,
                    ) shouldBe
                        null
                }
            }

            When("비회원이 공개 링크를 공개 상세로 조회하면") {
                Then("익명과 같은 공개 상세가 보인다") {
                    val linkId = sharedLink.id!!
                    val stored =
                        linkRepository
                            .findById(linkId)
                            .shouldNotBeNull()
                    val detail = getLinkDetailService.getPublicLinkDetail(linkId)
                    val storedFolder =
                        folderRepository
                            .findById(stored.folderId!!)
                            .shouldNotBeNull()
                    val json =
                        Json
                            .encodeToJsonElement(detail)
                            .jsonObject

                    (detail.title to detail.url) shouldBe (stored.title to stored.url)
                    detail.id shouldBe linkId
                    detail.folderId shouldBe storedFolder.id
                    detail.folderName shouldBe storedFolder.name
                    detail.folderEmoji shouldBe storedFolder.emoji
                    detail.thumbnailUrl shouldBe stored.thumbnailUrl
                    detail.faviconUrl shouldBe stored.faviconUrl
                    detail.isVideo shouldBe stored.isVideo
                    detail.content.excerpt shouldBe null
                    detail.access shouldBe LinkAccess.PUBLIC
                    json["todos"] shouldBe JsonNull
                    json["actions"] shouldBe JsonNull
                    json.keys shouldBe
                        setOf(
                            "id",
                            "folderId",
                            "title",
                            "url",
                            "folderName",
                            "folderEmoji",
                            "thumbnailUrl",
                            "faviconUrl",
                            "isVideo",
                            "content",
                            "actions",
                            "todos",
                            "access",
                        )
                }
            }

            When("비회원이 비공개 링크를 멤버 상세로 조회하면") {
                Then("멤버 상세가 없다") {
                    getLinkDetailService.getMemberLinkDetailOrNull(
                        viewerId = outsider.id!!,
                        linkId = privateLink.id!!,
                    ) shouldBe
                        null
                }
            }

            When("비회원이 비공개 링크 상세를 조회하면") {
                val getDetail = suspend { getLinkDetailService.getPublicLinkDetail(privateLink.id!!) }

                Then("찾을 수 없는 링크와 같은 예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) { getDetail() }
                }
            }

            When("게스트가 같은 공개 링크를 조회하면") {
                Then("공개 목록에는 원문 표시 필드만 들어간다") {
                    val result =
                        getPublicFolderLinksService.getPublicLinks(
                            sharedLink.folderId!!,
                            null,
                            null,
                            ScrollRequest(),
                        )
                    val stored =
                        linkRepository
                            .findById(sharedLink.id!!)
                            .shouldNotBeNull()
                    val item =
                        result.contents
                            .single()

                    item.title shouldBe stored.title
                    item.url shouldBe stored.url
                    Json
                        .encodeToJsonElement(item)
                        .jsonObject.keys shouldBe
                        setOf("id", "title", "url", "thumbnailUrl", "faviconUrl", "isVideo", "contentExcerpt")
                }
            }
        }

        Given("본문 행 상태가 각기 다른 링크들") {
            lateinit var fixture: ContentDetailFixture

            beforeTest {
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                val member = userRepository.insert(UserFixture.createRandomValidUser())
                val sharedFolder =
                    folderRepository.insert(
                        FolderFixture.createFolderWith(
                            ownerId = owner.id!!,
                            sharedAt =
                                Clock.System
                                    .now(),
                        ),
                    )
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createOwnerMember(folderId = sharedFolder.id!!, userId = owner.id!!),
                )
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = sharedFolder.id!!, userId = member.id!!),
                )

                suspend fun insertLink(): Long =
                    linkRepository
                        .insert(
                            LinkFixture.createRandomLinkOf(ownerId = owner.id!!, folderId = sharedFolder.id),
                        ).id!!

                val now = RandomFixture.randomPastInstant()
                val withoutRow = insertLink()
                val pending = insertLink()
                val collected = insertLink()
                val tinyCollected = insertLink()
                val failed = insertLink()
                val blocked = insertLink()
                val collectedText = LinkContentFixture.randomBodyText(RandomFixture.randomInt(200, 2_000))
                linkContentRepository.insertAll(
                    listOf(
                        LinkContentFixture.createPendingContentOf(linkId = pending),
                        LinkContentFixture.createCollectedContentOf(linkId = collected, text = collectedText),
                        LinkContentFixture.createCollectedContentOf(
                            linkId = tinyCollected,
                            text = LinkContentFixture.randomBodyText(3),
                        ),
                        LinkContentFixture
                            .createClaimedContentOf(linkId = failed)
                            .fail(code = ContentFailureCode.NOT_HTML, retryAfterSeconds = null, now = now),
                        LinkContentFixture
                            .createClaimedContentOf(linkId = blocked)
                            .fail(code = ContentFailureCode.LOGIN_REQUIRED, retryAfterSeconds = null, now = now),
                    ),
                )
                fixture =
                    ContentDetailFixture(
                        ownerId = owner.id!!,
                        memberId = member.id!!,
                        withoutRow = withoutRow,
                        pending = pending,
                        collected = collected,
                        collectedText = collectedText,
                        tinyCollected = tinyCollected,
                        failed = failed,
                        blocked = blocked,
                    )
            }

            When("행이 없으면") {
                val links = fixture
                val response = getLinkDetailService.getMemberLinkDetail(links.ownerId, links.withoutRow)

                Then("content가 null이다") {
                    response.content shouldBe null
                }
            }

            When("PENDING이면") {
                val links = fixture
                val response = getLinkDetailService.getMemberLinkDetail(links.ownerId, links.pending)

                Then("content.excerpt가 null이고 isPending이 참이다") {
                    response.content shouldBe LinkContentResponse(excerpt = null, isPending = true)
                }
            }

            When("COLLECTED이면") {
                val links = fixture
                val response = getLinkDetailService.getMemberLinkDetail(links.ownerId, links.collected)

                Then("content.excerpt가 발췌이고 isPending이 거짓이며 본문 전체는 응답에 없다") {
                    val stored =
                        linkContentRepository
                            .findByLinkId(links.collected)
                            .shouldNotBeNull()
                    response.content shouldBe
                        LinkContentResponse(
                            excerpt =
                                stored.excerpt
                                    .shouldNotBeNull(),
                            isPending = false,
                        )
                    Json.encodeToString(response) shouldNotContain links.collectedText
                }
            }

            When("COLLECTED인데 발췌가 없는(3자 이하) 본문이면") {
                val links = fixture
                val response = getLinkDetailService.getMemberLinkDetail(links.ownerId, links.tinyCollected)

                Then("content.excerpt가 null이고 isPending이 거짓이다") {
                    linkContentRepository
                        .findByLinkId(links.tinyCollected)
                        .shouldNotBeNull()
                        .status shouldBe
                        ContentStatus.COLLECTED
                    response.content shouldBe LinkContentResponse(excerpt = null, isPending = false)
                }
            }

            When("FAILED·BLOCKED이면") {
                val links = fixture
                val failed = getLinkDetailService.getMemberLinkDetail(links.ownerId, links.failed)
                val blocked = getLinkDetailService.getMemberLinkDetail(links.ownerId, links.blocked)

                Then("content.excerpt가 null이고 isPending이 거짓이다") {
                    failed.content shouldBe LinkContentResponse(excerpt = null, isPending = false)
                    blocked.content shouldBe LinkContentResponse(excerpt = null, isPending = false)
                }
            }

            When("공유 폴더 멤버가 보면") {
                val links = fixture
                val asOwner = getLinkDetailService.getMemberLinkDetail(links.ownerId, links.collected)
                val asMember = getLinkDetailService.getMemberLinkDetail(links.memberId, links.collected)

                Then("소유자와 같은 content가 나온다") {
                    asMember.content
                        .shouldNotBeNull()
                    asMember.content shouldBe asOwner.content
                }
            }
        }
    })

private fun Action.toExpectedAction() =
    LinkDetailActionQuery(
        id = id!!,
        title = title,
        completedAt = completedAt,
        reminderAt = reminderAt,
        repeatUntil = repeatUntil,
        repeatDays = repeatDays,
        repeatTime = repeatTime?.toString(),
        repeatTimezone = repeatTimezone?.id,
    )

private class ContentDetailFixture(
    val ownerId: Long,
    val memberId: Long,
    val withoutRow: Long,
    val pending: Long,
    val collected: Long,
    val collectedText: String,
    val tinyCollected: Long,
    val failed: Long,
    val blocked: Long,
)
