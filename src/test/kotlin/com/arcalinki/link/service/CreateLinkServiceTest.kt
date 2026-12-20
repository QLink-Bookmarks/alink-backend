package com.arcalinki.link.service

import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.link.dto.CreateLinkActionRequest
import com.arcalinki.link.dto.CreateLinkRequest
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.service.CreateLinkService
import com.arcalinki.link.service.GetLinksService
import com.arcalinki.link.worker.LinkPreviewFillSignal
import com.arcalinki.linkcontent.domain.ContentPriority
import com.arcalinki.linkcontent.domain.ContentStatus
import com.arcalinki.linkcontent.repository.LinkContentRepository
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.drainLinkIds
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.withPublication
import com.arcalinki.support.getPublicLinks
import com.arcalinki.support.koinGet
import com.arcalinki.support.truncatedToSecond
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.toKotlinInstant

class CreateLinkServiceTest :
    BaseServiceTest({
        val createLinkService = koinGet<CreateLinkService>()
        val urlResolver = koinGet<PreviewImageUrlResolver>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val folderMemberRepository = koinGet<FolderMemberRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val linkContentRepository = koinGet<LinkContentRepository>()
        val previewFillSignal = koinGet<LinkPreviewFillSignal>()
        val tx = koinGet<TransactionRunner>()
        val publicLinks = koinGet<GetLinksService>()

        suspend fun <T> withCommittedUser(block: suspend (User) -> T): T =
            CoroutineScope(Dispatchers.IO)
                .async {
                    val owner = tx.required { userRepository.insert(UserFixture.createRandomValidUser()) }
                    try {
                        block(owner)
                    } finally {
                        tx.required { userRepository.deleteById(owner.id!!) }
                    }
                }.await()

        suspend fun committedLinkUrlsOf(ownerId: Long): List<String> =
            CoroutineScope(Dispatchers.IO)
                .async { tx.readOnly { linkRepository.findAllUrlsByOwnerId(ownerId) } }
                .await()

        Given("개인 비공개 폴더와 쓰기 권한이 있는 공개 공유 폴더") {
            lateinit var privateFolder: Folder
            lateinit var publicFolder: Folder
            var writerId = 0L

            beforeTest {
                writerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val folderOwnerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                privateFolder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(writerId))
                publicFolder =
                    folderRepository.insert(
                        FolderFixture
                            .createSharedFolderOf(
                                folderOwnerId,
                            ).withPublication(),
                    )
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = publicFolder.id!!, userId = writerId),
                )
            }

            When("공개값 생략으로 원문을 저장하면") {
                Then("공개 폴더에서만 공개된다") {
                    for ((folderId, expectedVisibility) in listOf(
                        publicFolder.id to publicFolder.isPublished,
                        privateFolder.id to false,
                        null to false,
                    )) {
                        val result =
                            createLinkService.createLink(
                                writerId,
                                LinkFixture.createValidLinkRequest(folderId = folderId),
                            )

                        (
                            linkRepository
                                .findById(result.id)!!
                                .turnsPublicAt != null
                        ) shouldBe expectedVisibility
                    }
                }
            }

            When("공개 폴더에서 비공개를 선택하고 액션과 함께 저장하면") {
                val create =
                    suspend {
                        createLinkService.createLink(
                            writerId,
                            LinkFixture.createValidLinkRequest(
                                folderId = publicFolder.id,
                                isPublic = false,
                                actions =
                                    listOf(
                                        CreateLinkActionRequest(title = RandomFixture.randomSentenceWithMax(50)),
                                    ),
                            ),
                        )
                    }

                Then("링크와 액션은 저장되고 익명 목록은 비어 있다") {
                    val result = create()
                    linkRepository
                        .findById(result.id)!!
                        .turnsPublicAt shouldBe null
                    actionRepository
                        .findAllByLinkId(result.id)
                        .size shouldBe 1
                    publicLinks
                        .getPublicLinks(publicFolder.id!!, null, null, ScrollRequest())
                        .contents
                        .shouldBeEmpty()
                }
            }

            When("비공개 폴더나 미분류에서 공개를 선택하면") {
                suspend fun create(folderId: Long?) =
                    createLinkService.createLink(
                        writerId,
                        LinkFixture.createValidLinkRequest(folderId = folderId, isPublic = true),
                    )

                Then("공개 조건 오류가 발생한다") {
                    for (folderId in listOf(privateFolder.id, null)) {
                        shouldThrowWithMessage<BusinessException>(
                            ErrorCode.LINK_PUBLIC_FOLDER_REQUIRED.message,
                        ) { create(folderId) }
                    }
                }
            }
        }

        Given("링크 생성 서비스 테스트") {
            lateinit var user: User
            lateinit var folder: Folder

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                folder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(user.id!!))
            }

            When("링크 생성을") {
                val request =
                    CreateLinkRequest(
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        summary = RandomFixture.randomSentenceWithMax(1_000),
                        memo = RandomFixture.randomSentenceWithMax(1_000),
                        sourceType = LinkFixture.randomRequestSourceType(),
                        thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                        faviconUrl = LinkFixture.validPreviewUrlOf(urlResolver, kind = "favicon"),
                        isVideo = true,
                        tags = RandomFixture.randomSentenceList(),
                    )
                val expected = createLinkService.createLink(user.id!!, request)

                Then("성공한다") {
                    val actual = linkRepository.findById(expected.id)
                    val expectedTags =
                        request.tags
                            .distinct()

                    actual shouldNotBe null
                    actual!!.id shouldBe expected.id
                    actual.url shouldBe request.url
                    actual.title shouldBe request.title
                    actual.summary shouldBe request.summary
                    actual.memo shouldBe request.memo
                    actual.sourceType shouldBe request.sourceType
                    actual.thumbnailUrl shouldBe request.thumbnailUrl
                    actual.faviconUrl shouldBe request.faviconUrl
                    actual.isVideo shouldBe request.isVideo
                    actual.tags shouldBe expectedTags
                }
            }

            When("링크를 만들면") {
                val request =
                    CreateLinkRequest(
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        sourceType = LinkFixture.randomRequestSourceType(),
                        tags = RandomFixture.randomSentenceList(),
                    )

                Then("그 링크의 본문 행이 PENDING·INTERACTIVE로 1개 있다") {
                    val created = createLinkService.createLink(user.id!!, request)
                    val content = linkContentRepository.findByLinkId(created.id)

                    content shouldNotBe null
                    content!!.status shouldBe ContentStatus.PENDING
                    content.priority shouldBe ContentPriority.INTERACTIVE
                    content.sourceUrl shouldBe request.url
                    content.attempt shouldBe 0
                }
            }

            When("actions를 포함한 링크 생성을") {
                val ignoredReminderAt =
                    RandomFixture
                        .pastDateTime(3, TimeUnit.DAYS)
                        .toInstant()
                        .toKotlinInstant()
                val repeatUntil =
                    Clock.System
                        .now()
                        .plus(30.days)
                val actions =
                    listOf(
                        CreateLinkActionRequest(
                            title = RandomFixture.randomSentenceWithMax(50),
                            reminderAt = ignoredReminderAt,
                            repeatUntil = repeatUntil,
                            repeatDays = listOf(RepeatDay.MON, RepeatDay.FRI),
                            repeatTime = "20:10",
                            repeatTimezone = "Asia/Seoul",
                        ),
                        CreateLinkActionRequest(
                            title = RandomFixture.randomSentenceWithMax(50),
                            reminderAt = null,
                        ),
                    )
                val request =
                    CreateLinkRequest(
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        summary = RandomFixture.randomSentenceWithMax(1_000),
                        memo = RandomFixture.randomSentenceWithMax(1_000),
                        sourceType = LinkFixture.randomRequestSourceType(),
                        thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                        tags = RandomFixture.randomSentenceList(),
                        actions = actions,
                    )
                val expected = createLinkService.createLink(user.id!!, request)

                Then("링크와 actions를 함께 저장한다") {
                    val actualLink = linkRepository.findById(expected.id)
                    val actualActions = actionRepository.findAllByLinkIdForLinkDetail(expected.id)

                    actualLink shouldNotBe null
                    actualActions.map { it.title } shouldContainExactly actions.map { it.title }
                    actualActions
                        .first()
                        .reminderAt shouldNotBe ignoredReminderAt
                    actualActions
                        .first()
                        .repeatUntil
                        .truncatedToSecond() shouldBe repeatUntil.truncatedToSecond()
                    actualActions
                        .first()
                        .repeatDays shouldBe listOf(RepeatDay.MON, RepeatDay.FRI)
                    actualActions
                        .first()
                        .repeatTime shouldBe "20:10"
                    actualActions
                        .last()
                        .reminderAt shouldBe null

                    val notification =
                        notificationRepository
                            .findPendingByContext(
                                context = NotificationContext.ACTION,
                                contextId =
                                    actualActions
                                        .first()
                                        .id,
                            ).single()
                    notification.willFireAt shouldBe
                        actualActions
                            .first()
                            .reminderAt
                    notification.willFireAt shouldNotBe ignoredReminderAt
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId =
                                actualActions
                                    .last()
                                    .id,
                        ).size shouldBe 0
                }
            }

            When("로그인 사용자가 없으면") {
                val invalidUserId = RandomFixture.randomId()
                val request =
                    CreateLinkRequest(
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        summary = RandomFixture.randomSentenceWithMax(1_000),
                        memo = RandomFixture.randomSentenceWithMax(1_000),
                        sourceType = LinkFixture.randomRequestSourceType(),
                        thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                        tags = RandomFixture.randomSentenceList(),
                    )
                val create =
                    suspend {
                        createLinkService.createLink(invalidUserId, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) {
                        create()
                    }
                }
            }

            When("폴더 아이디가 요청에 포함됐지만 폴더가 없으면") {
                val invalidFolderId = RandomFixture.randomId()
                val request =
                    CreateLinkRequest(
                        folderId = invalidFolderId,
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        summary = RandomFixture.randomSentenceWithMax(1_000),
                        memo = RandomFixture.randomSentenceWithMax(1_000),
                        sourceType = LinkFixture.randomRequestSourceType(),
                        thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                        tags = RandomFixture.randomSentenceList(),
                    )
                val create =
                    suspend {
                        createLinkService.createLink(user.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_FOLDER_NOT_FOUND.message) {
                        create()
                    }
                }
            }

            When("공유 폴더의 멤버가 해당 폴더로 링크 생성을") {
                Then("성공한다") {
                    val owner = userRepository.insert(UserFixture.createRandomValidUser())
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
                        FolderMemberFixture.createMember(folderId = sharedFolder.id!!, userId = user.id!!),
                    )
                    val request =
                        CreateLinkRequest(
                            folderId = sharedFolder.id,
                            url = RandomFixture.randomUrl(),
                            title = RandomFixture.randomSentenceWithMax(300),
                            sourceType = LinkFixture.randomRequestSourceType(),
                            tags = RandomFixture.randomSentenceList(),
                        )

                    val response = createLinkService.createLink(user.id!!, request)
                    val createdLink = linkRepository.findById(response.id)

                    createdLink shouldNotBe null
                    createdLink!!.ownerId shouldBe user.id
                    createdLink.folderId shouldBe sharedFolder.id
                }
            }

            When("공유 폴더의 멤버가 아닌 사용자가 해당 폴더로 링크 생성을") {
                Then("예외를 반환한다") {
                    val owner = userRepository.insert(UserFixture.createRandomValidUser())
                    val sharedFolder =
                        folderRepository.insert(
                            FolderFixture.createFolderWith(
                                ownerId = owner.id!!,
                                sharedAt =
                                    Clock.System
                                        .now(),
                            ),
                        )
                    val request =
                        CreateLinkRequest(
                            folderId = sharedFolder.id,
                            url = RandomFixture.randomUrl(),
                            title = RandomFixture.randomSentenceWithMax(300),
                            sourceType = LinkFixture.randomRequestSourceType(),
                            tags = RandomFixture.randomSentenceList(),
                        )

                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_FOLDER_ACCESS_DENIED.message) {
                        createLinkService.createLink(user.id!!, request)
                    }
                }
            }

            When("action가 유효하지 않으면") {
                val request =
                    CreateLinkRequest(
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        summary = RandomFixture.randomSentenceWithMax(1_000),
                        memo = RandomFixture.randomSentenceWithMax(1_000),
                        sourceType = LinkFixture.randomRequestSourceType(),
                        thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                        tags = RandomFixture.randomSentenceList(),
                        actions =
                            listOf(
                                CreateLinkActionRequest(
                                    title = " ",
                                    reminderAt =
                                        RandomFixture
                                            .futureDateTime(
                                                3,
                                                TimeUnit.DAYS,
                                            ).toInstant()
                                            .toKotlinInstant(),
                                ),
                            ),
                    )
                val create =
                    suspend {
                        createLinkService.createLink(user.id!!, request)
                    }

                Then("action 생성 시 예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_TITLE_BLANK.message) {
                        create()
                    }
                }
            }
        }

        Given("로그인한 사용자") {
            lateinit var user: User

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                previewFillSignal.drainLinkIds()
                user = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("썸네일·파비콘 없이 링크를 만들면") {
                val request =
                    CreateLinkRequest(
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        sourceType = LinkFixture.randomRequestSourceType(),
                        tags = RandomFixture.randomSentenceList(),
                    )
                val create =
                    suspend {
                        createLinkService.createLink(user.id!!, request)
                    }

                Then("링크가 둘 다 비어 저장되고 채우기 시그널에 그 링크 id가 하나 들어온다") {
                    val created = create()
                    val actual = linkRepository.findById(created.id)

                    actual shouldNotBe null
                    actual!!.thumbnailUrl shouldBe null
                    actual.faviconUrl shouldBe null
                    previewFillSignal.drainLinkIds() shouldContainExactly listOf(created.id)
                }
            }

            When("썸네일만 보내 링크를 만들면") {
                val request =
                    CreateLinkRequest(
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        sourceType = LinkFixture.randomRequestSourceType(),
                        thumbnailUrl = LinkFixture.validPreviewUrlOf(urlResolver),
                        tags = RandomFixture.randomSentenceList(),
                    )
                val create =
                    suspend {
                        createLinkService.createLink(user.id!!, request)
                    }

                Then("채우기 시그널에 id가 들어오지 않는다") {
                    create()

                    previewFillSignal
                        .drainLinkIds()
                        .shouldBeEmpty()
                }
            }

            When("파비콘만 보내 링크를 만들면") {
                val request =
                    CreateLinkRequest(
                        url = RandomFixture.randomUrl(),
                        title = RandomFixture.randomSentenceWithMax(300),
                        sourceType = LinkFixture.randomRequestSourceType(),
                        faviconUrl = LinkFixture.validPreviewUrlOf(urlResolver, kind = "favicon"),
                        tags = RandomFixture.randomSentenceList(),
                    )
                val create =
                    suspend {
                        createLinkService.createLink(user.id!!, request)
                    }

                Then("채우기 시그널에 id가 들어오지 않는다") {
                    create()

                    previewFillSignal
                        .drainLinkIds()
                        .shouldBeEmpty()
                }
            }
        }

        Given("커밋된 로그인한 사용자") {
            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                previewFillSignal.drainLinkIds()
            }

            When("썸네일·파비콘 없이 보냈지만 트랜잭션 안에서 실패하면") {
                val create =
                    suspend {
                        withCommittedUser { owner ->
                            val request =
                                CreateLinkRequest(
                                    url = RandomFixture.randomUrl(),
                                    title = RandomFixture.randomSentenceWithMax(300),
                                    sourceType = LinkFixture.randomRequestSourceType(),
                                    tags = RandomFixture.randomSentenceList(),
                                    actions = listOf(CreateLinkActionRequest(title = " ")),
                                )
                            val result = runCatching { createLinkService.createLink(owner.id!!, request) }
                            result to committedLinkUrlsOf(owner.id!!)
                        }
                    }

                Then("링크가 저장되지 않고 채우기 시그널에 id가 들어오지 않는다") {
                    val (result, committedUrls) = create()

                    shouldThrowWithMessage<BusinessException>(
                        ErrorCode.ACTION_TITLE_BLANK.message,
                    ) { result.getOrThrow() }
                    committedUrls.shouldBeEmpty()
                    previewFillSignal
                        .drainLinkIds()
                        .shouldBeEmpty()
                }
            }
        }
    })
