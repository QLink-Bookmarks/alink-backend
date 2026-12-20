package com.arcalinki.link.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.service.GetLinksService
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.withPublication
import com.arcalinki.support.getPublicLinks
import com.arcalinki.support.koinGet
import com.arcalinki.support.runWhileFolderLocked
import com.arcalinki.support.runWhileLinkLocked
import com.arcalinki.support.searchTextOf
import com.arcalinki.support.truncatedToSecond
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.toKotlinInstant

class PatchLinkServiceTest :
    BaseServiceTest({
        val patchLinkService = koinGet<PatchLinkService>()
        val setLinkPrivacyService = koinGet<SetLinkPrivacyService>()
        val tx = koinGet<TransactionRunner>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val scheduleActionNotificationService = koinGet<ScheduleActionNotificationService>()
        val publicLinks = koinGet<GetLinksService>()

        Given("공개 폴더 두 개와 개인 비공개 폴더") {
            lateinit var source: Folder
            lateinit var publicTarget: Folder
            lateinit var privateTarget: Folder
            lateinit var publicLink: Link
            lateinit var privateLink: Link

            beforeTest {
                val ownerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                source =
                    folderRepository.insert(
                        FolderFixture
                            .createValidUnsharedFolder(ownerId)
                            .withPublication(),
                    )
                publicTarget =
                    folderRepository.insert(
                        FolderFixture
                            .createValidUnsharedFolder(ownerId)
                            .withPublication(),
                    )
                privateTarget = folderRepository.insert(FolderFixture.createValidUnsharedFolder(ownerId))
                publicLink =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = ownerId,
                            folderId = source.id,
                            isPublic = source.isPublished,
                        ),
                    )
                privateLink =
                    linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = source.id))
                for (link in listOf(publicLink, privateLink)) {
                    actionRepository.insert(ActionFixture.createRandomActionOf(linkId = link.id!!, ownerId = ownerId))
                }
            }

            When("전용 PUT으로 공개값만 변경하면") {
                Then("링크 소속과 메모는 유지하고 새 공개값을 저장한다") {
                    val id = privateLink.id!!
                    val response =
                        setLinkPrivacyService.setPrivacy(loginId = privateLink.ownerId, linkId = id, isPublic = true)
                    val stored = linkRepository.findById(id)!!

                    response.isPublic shouldBe true
                    (stored.turnsPublicAt != null) shouldBe source.isPublished
                    stored.folderId shouldBe privateLink.folderId
                    stored.memo shouldBe privateLink.memo
                }
            }

            When("비공개 폴더로 옮긴 후 전용 PUT으로 공개를 요청하면") {
                val memo = RandomFixture.randomSentenceWithMax(50)
                val publish =
                    suspend {
                        setLinkPrivacyService.setPrivacy(
                            loginId = publicLink.ownerId,
                            linkId = publicLink.id!!,
                            isPublic = true,
                        )
                    }

                Then("공개 오류가 발생하고 이동과 메모 수정은 저장된다") {
                    val request = LinkFixture.createPatchLinkRequest(folderId = privateTarget.id, memo = memo)
                    patchLinkService
                        .patchLink(publicLink.ownerId, publicLink.id!!, request)
                        .isPublic shouldBe false
                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.LINK_PUBLIC_FOLDER_REQUIRED.message,
                    ) { publish() }
                    val stored = linkRepository.findById(publicLink.id!!)!!
                    stored.folderId shouldBe privateTarget.id
                    stored.turnsPublicAt shouldBe null
                    stored.memo shouldBe memo
                }
            }

            When("비공개 링크를 공개 폴더로 옮기면") {
                Then("링크와 관련 액션을 익명 조회에서 제외한다") {
                    val id = privateLink.id!!
                    val response =
                        patchLinkService.patchLink(
                            privateLink.ownerId,
                            id,
                            LinkFixture.createPatchLinkRequest(folderId = publicTarget.id),
                        )

                    response.isPublic shouldBe false
                    linkRepository
                        .findById(id)!!
                        .folderId shouldBe publicTarget.id
                    linkRepository
                        .findById(id)!!
                        .turnsPublicAt shouldBe null
                    publicLinks
                        .getPublicLinks(publicTarget.id!!, null, null, ScrollRequest())
                        .contents shouldBe
                        emptyList()
                }
            }

            When("소속 폴더가 삭제된 링크를 새 공개 폴더에 옮기면") {
                Then("외래 키로 미분류된 링크의 이전 공개 시각이 되살아나지 않는다") {
                    val id = publicLink.id!!
                    folderRepository.deleteById(source.id!!)
                    val unfiled = linkRepository.findById(id)!!
                    unfiled.folderId shouldBe null
                    unfiled.turnsPublicAt shouldBe publicLink.turnsPublicAt

                    val request = LinkFixture.createPatchLinkRequest(folderId = publicTarget.id)
                    patchLinkService
                        .patchLink(publicLink.ownerId, id, request)
                        .isPublic shouldBe false
                    val stored = linkRepository.findById(id)!!
                    stored.folderId shouldBe publicTarget.id
                    stored.turnsPublicAt shouldBe null
                }
            }

            When("공개 링크를 메모만 수정한 뒤 공개 폴더, 비공개 폴더, 미분류 순으로 옮기면") {
                Then("공개 대상에서는 공개를 유지하고 나머지 대상에서는 비공개 처리한다") {
                    val id = publicLink.id!!

                    suspend fun patch(folderId: Long?) =
                        patchLinkService.patchLink(
                            publicLink.ownerId,
                            id,
                            LinkFixture.createPatchLinkRequest(
                                folderId = folderId,
                                memo = RandomFixture.randomSentenceWithMax(50),
                            ),
                        )

                    patch(null).isPublic shouldBe true
                    linkRepository
                        .findById(id)!!
                        .turnsPublicAt shouldBe publicLink.turnsPublicAt
                    patch(publicTarget.id).isPublic shouldBe true
                    linkRepository
                        .findById(id)!!
                        .turnsPublicAt shouldBe publicLink.turnsPublicAt
                    patch(privateTarget.id).isPublic shouldBe false
                    linkRepository
                        .findById(id)!!
                        .turnsPublicAt shouldBe null
                    publicLinks
                        .getPublicLinks(publicTarget.id!!, null, null, ScrollRequest())
                        .contents shouldBe
                        emptyList()
                    patch(0).isPublic shouldBe false
                    linkRepository
                        .findById(id)!!
                        .folderId shouldBe null
                }
            }
        }

        Given("링크 부분 수정 서비스 테스트") {
            lateinit var user: User
            lateinit var otherUser: User
            lateinit var folder: Folder
            lateinit var otherFolder: Folder
            lateinit var link: Link
            lateinit var otherLink: Link
            lateinit var firstAction: Action
            lateinit var secondAction: Action
            lateinit var otherUserAction: Action
            lateinit var otherLinkAction: Action

            beforeTest {
                tx.required {
                    user = userRepository.insert(UserFixture.createRandomValidUser())
                    otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                    folder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(user.id!!))
                    otherFolder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(otherUser.id!!))
                    link =
                        linkRepository.insert(
                            LinkFixture.createRandomLinkOf(
                                ownerId = user.id!!,
                                folderId = folder.id,
                                memo = RandomFixture.randomSentenceWithMax(1000),
                                tags = listOf("first", "second"),
                                thumbnailUrl = RandomFixture.randomPreviewUrl(),
                                faviconUrl = RandomFixture.randomPreviewUrl(kind = "favicon"),
                                isVideo = true,
                            ),
                        )
                    otherLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = otherUser.id!!))
                    firstAction =
                        actionRepository.insert(
                            ActionFixture.createRandomActionOf(
                                linkId = link.id!!,
                                ownerId = user.id!!,
                                title = "first-action",
                                reminderAt =
                                    RandomFixture
                                        .randomDateTime()
                                        .toInstant()
                                        .toKotlinInstant(),
                            ),
                        )
                    secondAction =
                        actionRepository.insert(
                            ActionFixture
                                .createRandomActionOf(
                                    linkId = link.id!!,
                                    ownerId = user.id!!,
                                    title = "second-action",
                                ).complete(
                                    RandomFixture
                                        .randomDateTime()
                                        .toInstant()
                                        .toKotlinInstant(),
                                ),
                        )
                    otherUserAction =
                        actionRepository.insert(
                            ActionFixture.createRandomActionOf(
                                linkId = otherLink.id!!,
                                ownerId = otherUser.id!!,
                            ),
                        )
                    val anotherOwnLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                    otherLinkAction =
                        actionRepository.insert(
                            ActionFixture.createRandomActionOf(
                                linkId = anotherOwnLink.id!!,
                                ownerId = user.id!!,
                            ),
                        )
                }
            }

            When("memo만 수정하면") {
                val newMemo = RandomFixture.randomSentenceWithMax(1000)
                val request =
                    LinkFixture.createPatchLinkRequest(
                        memo = newMemo,
                    )

                Then("다른 필드는 유지한다") {
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)
                    val actual = linkRepository.findById(link.id!!)

                    response.memo shouldBe newMemo
                    response.folderId shouldBe link.folderId
                    response.tags shouldBe link.tags
                    response.actions
                        .shouldHaveSize(2)

                    actual shouldNotBe null
                    actual!!.memo shouldBe newMemo
                    actual.folderId shouldBe link.folderId
                    actual.tags shouldBe link.tags
                    actual.thumbnailUrl shouldBe link.thumbnailUrl
                    actual.faviconUrl shouldBe link.faviconUrl
                    actual.isVideo shouldBe link.isVideo
                }
            }

            When("메모·태그·폴더를 바꾸면") {
                val newMemo = RandomFixture.randomSentenceWithMax(1000)
                val newTags = listOf("patched-${RandomFixture.randomId()}", "tag-${RandomFixture.randomId()}")
                val patch =
                    suspend {
                        patchLinkService.patchLink(
                            user.id!!,
                            link.id!!,
                            LinkFixture.createPatchLinkRequest(folderId = 0L, memo = newMemo, tags = newTags),
                        )
                    }

                Then("links.url은 그대로이고 search_text에 새 메모·태그와 기존 URL이 모두 들어 있다") {
                    patch()
                    val actual = linkRepository.findById(link.id!!)
                    val searchText = searchTextOf(link.id!!)

                    actual!!.url shouldBe link.url
                    actual.folderId shouldBe null
                    actual.memo shouldBe newMemo
                    actual.tags shouldBe newTags
                    searchText shouldBe
                        listOf(
                            link.title,
                            link.url,
                            newTags.joinToString(" "),
                            link.summary
                                .orEmpty(),
                            newMemo,
                        ).joinToString(" ")
                }
            }

            When("null 요청만 보내면") {
                val request = LinkFixture.createPatchLinkRequest()

                Then("아무 필드도 변경하지 않는다") {
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)
                    val actual = linkRepository.findById(link.id!!)
                    val actualActions = actionRepository.findAllByLinkId(link.id!!)

                    response.folderId shouldBe link.folderId
                    response.memo shouldBe link.memo
                    response.tags shouldBe link.tags
                    response.actions
                        .map { it.id } shouldContainExactly actualActions.map { it.id!! }

                    actual shouldNotBe null
                    actual!!.folderId shouldBe link.folderId
                    actual.memo shouldBe link.memo
                    actual.tags shouldBe link.tags
                }
            }

            When("memo를 빈 문자열로 보내고 folderId를 0으로 보내면") {
                val request =
                    LinkFixture.createPatchLinkRequest(
                        folderId = 0L,
                        memo = "",
                    )

                Then("둘 다 비운다") {
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)
                    val actual = linkRepository.findById(link.id!!)

                    response.folderId shouldBe null
                    response.memo shouldBe null

                    actual shouldNotBe null
                    actual!!.folderId shouldBe null
                    actual.memo shouldBe null
                }
            }

            When("tags를 빈 리스트로 보내면") {
                val request =
                    LinkFixture.createPatchLinkRequest(
                        tags = emptyList(),
                    )

                Then("태그를 모두 삭제한다") {
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)
                    val actual = linkRepository.findById(link.id!!)

                    response.tags shouldBe emptyList()
                    actual shouldNotBe null
                    actual!!.tags shouldBe emptyList()
                }
            }

            When("actions를 보내지 않으면") {
                val request =
                    LinkFixture.createPatchLinkRequest(
                        tags = listOf("patched"),
                    )

                Then("기존 actions를 유지한다") {
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)
                    val actualActions = actionRepository.findAllByLinkId(link.id!!)

                    response.actions
                        .map { it.id } shouldContainExactly actualActions.map { it.id!! }
                    actualActions.map { it.title } shouldContainExactly listOf(firstAction.title, secondAction.title)
                }
            }

            When("기존 action 수정과 신규 action 생성을 함께 하면") {
                Then("요청에 없는 기존 action는 삭제하고 완료 상태는 유지한다") {
                    scheduleActionNotificationService.createForAction(firstAction)
                    val updatedReminderAt =
                        RandomFixture
                            .pastDateTime(3, TimeUnit.DAYS)
                            .toInstant()
                            .toKotlinInstant()
                    val newReminderAt =
                        RandomFixture
                            .futureDateTime(3, TimeUnit.DAYS)
                            .toInstant()
                            .toKotlinInstant()
                    val repeatUntil =
                        Clock.System
                            .now()
                            .plus(30.days)
                    val request =
                        LinkFixture.createPatchLinkRequest(
                            actions =
                                listOf(
                                    LinkFixture.createPatchLinkActionRequest(
                                        id = secondAction.id,
                                        title = "patched-second",
                                        reminderAt = updatedReminderAt,
                                        repeatUntil = repeatUntil,
                                        repeatDays = listOf(RepeatDay.TUE),
                                        repeatTime = "18:20",
                                        repeatTimezone = "Asia/Seoul",
                                    ),
                                    LinkFixture.createPatchLinkActionRequest(
                                        title = "new-action",
                                        reminderAt = newReminderAt,
                                    ),
                                ),
                        )
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)
                    val actualActions = actionRepository.findAllByLinkId(link.id!!)

                    actualActions.shouldHaveSize(2)
                    actualActions.map { it.title } shouldContainExactly listOf("patched-second", "new-action")
                    actualActions
                        .first { it.id == secondAction.id!! }
                        .completedAt shouldBe secondAction.completedAt
                    actualActions
                        .first { it.id == secondAction.id!! }
                        .reminderAt shouldNotBe updatedReminderAt
                    actualActions
                        .first { it.id == secondAction.id!! }
                        .repeatUntil
                        .truncatedToSecond() shouldBe
                        repeatUntil.truncatedToSecond()
                    actualActions
                        .first { it.id == secondAction.id!! }
                        .repeatDays shouldBe listOf(RepeatDay.TUE)
                    actualActions
                        .first { it.id == secondAction.id!! }
                        .repeatTime
                        .toString() shouldBe "18:20"
                    actualActions
                        .first { it.id == secondAction.id!! }
                        .repeatTimezone
                        ?.id shouldBe "Asia/Seoul"
                    actionRepository.findById(firstAction.id!!) shouldBe null
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = firstAction.id!!,
                        ).size shouldBe 0

                    val newAction = actualActions.first { it.title == "new-action" }
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = newAction.id!!,
                        ).single()
                        .willFireAt shouldBe newReminderAt

                    response.actions
                        .map { it.title } shouldContainExactly listOf("patched-second", "new-action")
                    response.actions
                        .first { it.id == secondAction.id!! }
                        .repeatUntil
                        .truncatedToSecond() shouldBe
                        repeatUntil.truncatedToSecond()
                    response.actions
                        .first { it.id == secondAction.id!! }
                        .repeatDays shouldBe listOf(RepeatDay.TUE)
                    response.actions
                        .first { it.id == secondAction.id!! }
                        .repeatTime shouldBe "18:20"
                }
            }

            When("actions를 빈 리스트로 보내면") {
                val request =
                    LinkFixture.createPatchLinkRequest(
                        actions = emptyList(),
                    )

                Then("기존 actions를 모두 삭제한다") {
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)

                    response.actions shouldBe emptyList()
                    actionRepository.findAllByLinkId(link.id!!) shouldBe emptyList()
                }
            }

            When("action id가 중복되면") {
                val patch =
                    suspend {
                        val request =
                            LinkFixture.createPatchLinkRequest(
                                actions =
                                    listOf(
                                        LinkFixture.createPatchLinkActionRequest(id = firstAction.id, title = "first"),
                                        LinkFixture.createPatchLinkActionRequest(id = firstAction.id, title = "second"),
                                    ),
                            )
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_DUPLICATE_ID.message) {
                        patch()
                    }
                }
            }

            When("없는 action id를 보내면") {
                val request =
                    LinkFixture.createPatchLinkRequest(
                        actions =
                            listOf(
                                LinkFixture.createPatchLinkActionRequest(
                                    id = RandomFixture.randomId(),
                                    title = "missing",
                                ),
                            ),
                    )
                val patch =
                    suspend {
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_NOT_FOUND.message) {
                        patch()
                    }
                }
            }

            When("다른 사용자 action id를 보내면") {
                val patch =
                    suspend {
                        val request =
                            LinkFixture.createPatchLinkRequest(
                                actions =
                                    listOf(
                                        LinkFixture.createPatchLinkActionRequest(
                                            id = otherUserAction.id,
                                            title = "invalid",
                                        ),
                                    ),
                            )
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_DIFFERENT_OWNER.message) {
                        patch()
                    }
                }
            }

            When("다른 링크의 본인 action id를 보내면") {
                val patch =
                    suspend {
                        val request =
                            LinkFixture.createPatchLinkRequest(
                                actions =
                                    listOf(
                                        LinkFixture.createPatchLinkActionRequest(
                                            id = otherLinkAction.id,
                                            title = "invalid",
                                        ),
                                    ),
                            )
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_DIFFERENT_LINK.message) {
                        patch()
                    }
                }
            }

            When("action가 유효하지 않으면") {
                val patch =
                    suspend {
                        val request =
                            LinkFixture.createPatchLinkRequest(
                                memo = "patched-memo",
                                actions =
                                    listOf(
                                        LinkFixture.createPatchLinkActionRequest(
                                            id = secondAction.id,
                                            title = " ",
                                        ),
                                    ),
                            )
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("링크와 actions 모두 수정되지 않는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_TITLE_BLANK.message) {
                        patch()
                    }

                    val actualLink = linkRepository.findById(link.id!!)
                    val actualActions = actionRepository.findAllByLinkId(link.id!!)

                    actualLink shouldNotBe null
                    actualLink!!.memo shouldBe link.memo
                    actualActions.map { it.title } shouldContainExactly listOf(firstAction.title, secondAction.title)
                }
            }

            When("다른 사용자 폴더를 요청하면") {
                val patch =
                    suspend {
                        val request =
                            LinkFixture.createPatchLinkRequest(
                                folderId = otherFolder.id,
                            )
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_FOLDER_ACCESS_DENIED.message) {
                        patch()
                    }
                }
            }

            When("본인 링크가 아니면") {
                val request =
                    LinkFixture.createPatchLinkRequest(
                        memo = "patched",
                    )
                val patch =
                    suspend {
                        patchLinkService.patchLink(user.id!!, otherLink.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_DIFFERENT_OWNER.message) {
                        patch()
                    }
                }
            }
        }

        Given("폴더·메모·태그·액션이 있는 로그인 사용자의 링크") {
            lateinit var link: Link

            beforeTest {
                val ownerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val folder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(ownerId))
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = ownerId,
                            folderId = folder.id,
                            title = RandomFixture.randomUuid(),
                            memo = RandomFixture.randomSentenceWithMax(1000),
                            faviconUrl = RandomFixture.randomPreviewUrl(kind = "favicon"),
                            createdAt = RandomFixture.randomPastInstant(),
                        ),
                    )
                actionRepository.insert(ActionFixture.createRandomActionOf(linkId = link.id!!, ownerId = ownerId))
            }

            When("제목만 보내면") {
                val title = " '${RandomFixture.randomUuid()}' "
                val request =
                    LinkFixture
                        .createPatchLinkRequest()
                        .copy(title = title)

                Then("제목을 그대로 저장해 응답에 싣고 다른 필드를 유지한다") {
                    val linkId = link.id!!
                    val actions = actionRepository.findAllByLinkIdForLinkDetail(linkId)
                    val response = patchLinkService.patchLink(link.ownerId, linkId, request)
                    val stored = linkRepository.findById(linkId)!!

                    stored.title shouldBe title
                    response.title shouldBe stored.title
                    stored.folderId shouldBe link.folderId
                    stored.memo shouldBe link.memo
                    stored.tags shouldBe link.tags
                    stored.url shouldBe link.url
                    stored.summary shouldBe link.summary
                    stored.thumbnailUrl shouldBe link.thumbnailUrl
                    stored.faviconUrl shouldBe link.faviconUrl
                    actionRepository.findAllByLinkIdForLinkDetail(linkId) shouldBe actions
                }
            }

            When("제목을 생략하고 메모만 보내면") {
                val memo = RandomFixture.randomUuid()
                val request = LinkFixture.createPatchLinkRequest(memo = memo)

                Then("메모를 저장하고 응답에 기존 제목을 싣는다") {
                    val response = patchLinkService.patchLink(link.ownerId, link.id!!, request)
                    val stored = linkRepository.findById(link.id!!)!!

                    stored.memo shouldBe memo
                    stored.title shouldBe link.title
                    response.title shouldBe link.title
                }
            }

            When("제목·메모·태그·폴더를 함께 보내면") {
                lateinit var target: Folder
                val title = RandomFixture.randomUuid()
                val memo = RandomFixture.randomSentenceWithMax(1000)
                val tags = listOf(RandomFixture.randomUuid())

                beforeTest {
                    target = folderRepository.insert(FolderFixture.createValidUnsharedFolder(link.ownerId))
                }

                Then("네 값을 모두 저장한다") {
                    val request =
                        LinkFixture
                            .createPatchLinkRequest(
                                folderId = target.id,
                                memo = memo,
                                tags = tags,
                            ).copy(title = title)
                    patchLinkService.patchLink(link.ownerId, link.id!!, request)
                    val stored = linkRepository.findById(link.id!!)!!

                    stored.folderId shouldBe target.id
                    stored.title shouldBe title
                    stored.memo shouldBe memo
                    stored.tags shouldBe tags
                }
            }

            When("제목을 바꾸면") {
                val title = RandomFixture.randomUuid()
                val request =
                    LinkFixture
                        .createPatchLinkRequest()
                        .copy(title = title)

                Then("검색 값에는 새 제목과 기존 URL·메모·태그·요약이 들어 있다") {
                    patchLinkService.patchLink(link.ownerId, link.id!!, request)

                    searchTextOf(link.id!!) shouldBe
                        listOf(
                            title,
                            link.url,
                            link.tags
                                .joinToString(" "),
                            link.summary
                                .orEmpty(),
                            link.memo
                                .orEmpty(),
                        ).joinToString(" ")
                }
            }

            When("다른 제목을 보내면") {
                val request =
                    LinkFixture
                        .createPatchLinkRequest()
                        .copy(title = RandomFixture.randomUuid())

                Then("링크의 수정 시각이 늦어진다") {
                    patchLinkService.patchLink(link.ownerId, link.id!!, request)

                    linkRepository
                        .findById(link.id!!)!!
                        .updatedAt!! shouldBeGreaterThan link.updatedAt!!
                }
            }

            When("지금과 같은 제목만 보내면") {
                Then("링크의 수정 시각을 유지한다") {
                    val request =
                        LinkFixture
                            .createPatchLinkRequest()
                            .copy(title = link.title)
                    patchLinkService.patchLink(link.ownerId, link.id!!, request)

                    linkRepository
                        .findById(link.id!!)!!
                        .updatedAt shouldBe link.updatedAt
                }
            }

            When("같은 새 제목을 두 번 보내면") {
                val title = RandomFixture.randomUuid()
                val request =
                    LinkFixture
                        .createPatchLinkRequest()
                        .copy(title = title)

                Then("첫 요청에서 제목을 저장하고 두 번째 요청에서도 수정 시각을 유지한다") {
                    val linkId = link.id!!
                    patchLinkService.patchLink(link.ownerId, linkId, request)
                    val first = linkRepository.findById(linkId)!!
                    patchLinkService.patchLink(link.ownerId, linkId, request)
                    val second = linkRepository.findById(linkId)!!

                    first.title shouldBe title
                    second.title shouldBe title
                    second.updatedAt shouldBe first.updatedAt
                }
            }

            When("공백 제목과 메모·액션을 함께 보내면") {
                val request =
                    LinkFixture
                        .createPatchLinkRequest(
                            memo = RandomFixture.randomUuid(),
                            actions = listOf(LinkFixture.createPatchLinkActionRequest()),
                        ).copy(title = " \t")
                val patch = suspend { patchLinkService.patchLink(link.ownerId, link.id!!, request) }

                Then("요청이 거절되고 제목·메모·액션을 유지한다") {
                    val linkId = link.id!!
                    val actions = actionRepository.findAllByLinkIdForLinkDetail(linkId)

                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_TITLE_BLANK.message) { patch() }

                    val stored = linkRepository.findById(linkId)!!
                    stored.title shouldBe link.title
                    stored.memo shouldBe link.memo
                    actionRepository.findAllByLinkIdForLinkDetail(linkId) shouldBe actions
                }
            }
        }

        Given("존재하지 않는 링크") {
            lateinit var owner: User

            beforeTest {
                owner = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("제목을 보내면") {
                val linkId = RandomFixture.randomId()
                val request =
                    LinkFixture
                        .createPatchLinkRequest()
                        .copy(title = RandomFixture.randomUuid())
                val patch = suspend { patchLinkService.patchLink(owner.id!!, linkId, request) }

                Then("링크를 찾을 수 없다는 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) { patch() }
                }
            }
        }

        Given("다른 트랜잭션이 링크를 잠그고 AI 결과(요약·태그)를 쓰는 중인 커밋된 링크") {
            lateinit var link: Link

            beforeTest {
                link =
                    CoroutineScope(Dispatchers.IO)
                        .async {
                            tx.required {
                                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                                linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!))
                            }
                        }.await()
            }

            afterTest {
                CoroutineScope(Dispatchers.IO)
                    .async { tx.required { userRepository.deleteById(link.ownerId) } }
                    .await()
            }

            When("제목만 보내면") {
                val title = RandomFixture.randomUuid()
                val aiSummary = RandomFixture.randomSentenceWithMax(1000)
                val aiTags = listOf(RandomFixture.randomUuid())
                val request =
                    LinkFixture
                        .createPatchLinkRequest()
                        .copy(title = title)

                Then("잠금을 기다린 뒤 AI의 요약과 태그를 유지하고 요청 제목을 저장한다") {
                    val stored =
                        CoroutineScope(Dispatchers.IO)
                            .async {
                                val linkId = link.id!!
                                runWhileLinkLocked(
                                    tx = tx,
                                    holdLock = {
                                        linkRepository.findByIdForUpdate(linkId)
                                        linkRepository.updateAiResult(
                                            linkId = linkId,
                                            folderId = link.folderId,
                                            title = link.title,
                                            summary = aiSummary,
                                            tags = aiTags,
                                            status = LinkStatus.A,
                                            lastAiJobId = null,
                                        )
                                    },
                                    action = { patchLinkService.patchLink(link.ownerId, linkId, request) },
                                )
                                tx.readOnly { linkRepository.findById(linkId)!! }
                            }.await()

                    stored.title shouldBe title
                    stored.summary shouldBe aiSummary
                    stored.tags shouldBe aiTags
                }
            }
        }

        Given("다른 트랜잭션이 링크를 잠그고 AI 결과(태그)를 쓰는 중인 커밋된 링크") {
            When("메모만 PATCH하면") {
                val newMemo = RandomFixture.randomSentenceWithMax(1000)
                val aiTags = listOf("ai-${RandomFixture.randomId()}")
                val patchDuringAiWrite =
                    suspend {
                        CoroutineScope(Dispatchers.IO)
                            .async {
                                val (owner, link) =
                                    tx.required {
                                        val owner = userRepository.insert(UserFixture.createRandomValidUser())
                                        owner to
                                            linkRepository.insert(
                                                LinkFixture.createRandomLinkOf(
                                                    ownerId = owner.id!!,
                                                    tags = listOf("before"),
                                                ),
                                            )
                                    }
                                try {
                                    runWhileLinkLocked(
                                        tx = tx,
                                        holdLock = {
                                            linkRepository.findByIdForUpdate(link.id!!)
                                            linkRepository.updateAiResult(
                                                linkId = link.id!!,
                                                folderId = link.folderId,
                                                title = link.title,
                                                summary = link.summary,
                                                tags = aiTags,
                                                status = LinkStatus.A,
                                                lastAiJobId = null,
                                            )
                                        },
                                        action = {
                                            patchLinkService.patchLink(
                                                owner.id!!,
                                                link.id!!,
                                                LinkFixture.createPatchLinkRequest(memo = newMemo),
                                            )
                                        },
                                    )
                                    tx.readOnly { linkRepository.findById(link.id!!)!! }
                                } finally {
                                    tx.required { userRepository.deleteById(owner.id!!) }
                                }
                            }.await()
                    }

                Then("잠금을 기다린 뒤 최신 태그를 지키고 메모만 바꾼다") {
                    val actual = patchDuringAiWrite()

                    actual.tags shouldBe aiTags
                    actual.status shouldBe LinkStatus.A
                    actual.memo shouldBe newMemo
                }
            }
        }

        Given("다른 트랜잭션이 폴더를 잠근 뒤 링크를 잠그고 AI 결과(태그)를 쓰는 중인 커밋된 링크") {
            When("링크를 그 폴더로 PATCH하면") {
                val aiTags = listOf("ai-${RandomFixture.randomId()}")
                val patchDuringFolderLock =
                    suspend {
                        CoroutineScope(Dispatchers.IO)
                            .async {
                                val (folder, link) =
                                    tx.required {
                                        val owner = userRepository.insert(UserFixture.createRandomValidUser())
                                        folderRepository.insert(FolderFixture.createValidUnsharedFolder(owner.id!!)) to
                                            linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!))
                                    }
                                try {
                                    runWhileFolderLocked(
                                        tx = tx,
                                        holdLock = { folderRepository.findAllByIdsForUpdate(listOf(folder.id!!)) },
                                        afterWaiting = {
                                            linkRepository.findByIdForUpdate(link.id!!)
                                            linkRepository.updateAiResult(
                                                linkId = link.id!!,
                                                folderId = link.folderId,
                                                title = link.title,
                                                summary = link.summary,
                                                tags = aiTags,
                                                status = LinkStatus.A,
                                                lastAiJobId = null,
                                            )
                                        },
                                        action = {
                                            patchLinkService.patchLink(
                                                link.ownerId,
                                                link.id!!,
                                                LinkFixture.createPatchLinkRequest(folderId = folder.id),
                                            )
                                        },
                                    )
                                    folder to tx.readOnly { linkRepository.findById(link.id!!)!! }
                                } finally {
                                    tx.required { userRepository.deleteById(link.ownerId) }
                                }
                            }.await()
                    }

                Then("폴더 잠금을 먼저 기다려 교착 없이 AI 태그를 지키고 폴더를 옮긴다") {
                    val (folder, actual) = patchDuringFolderLock()

                    actual.folderId shouldBe folder.id
                    actual.tags shouldBe aiTags
                }
            }
        }
    })
