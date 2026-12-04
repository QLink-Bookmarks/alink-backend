package com.qlink.link.service

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.common.scroll.ScrollRequest
import com.qlink.common.transaction.TransactionRunner
import com.qlink.folder.domain.Folder
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.domain.Link
import com.qlink.link.domain.LinkStatus
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.link.service.GetLinksService
import com.qlink.notification.domain.NotificationContext
import com.qlink.notification.repository.NotificationRepository
import com.qlink.notification.service.ScheduleTodoNotificationService
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.FolderMemberFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.TodoFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.fixture.withPublication
import com.qlink.support.getPublicLinks
import com.qlink.support.koinGet
import com.qlink.support.runWhileFolderLocked
import com.qlink.support.runWhileLinkLocked
import com.qlink.support.searchTextOf
import com.qlink.support.truncatedToSecond
import com.qlink.todo.domain.RepeatDay
import com.qlink.todo.domain.Todo
import com.qlink.todo.repository.TodoRepository
import com.qlink.user.domain.User
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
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
        val todoRepository = koinGet<TodoRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val scheduleTodoNotificationService = koinGet<ScheduleTodoNotificationService>()
        val publicLinks = koinGet<GetLinksService>()

        Given("공개 폴더 두 개와 개인 비공개 폴더") {
            lateinit var source: Folder
            lateinit var publicTarget: Folder
            lateinit var privateTarget: Folder
            lateinit var publicLink: Link
            lateinit var privateLink: Link

            beforeTest {
                val ownerId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                source =
                    folderRepository.insert(
                        FolderFixture.createValidUnsharedFolder(ownerId).withPublication(),
                    )
                publicTarget =
                    folderRepository.insert(
                        FolderFixture.createValidUnsharedFolder(ownerId).withPublication(),
                    )
                privateTarget = folderRepository.insert(FolderFixture.createValidUnsharedFolder(ownerId))
                publicLink =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = source.id, isPublic = source.isPublished),
                    )
                privateLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = source.id))
                for (link in listOf(publicLink, privateLink)) {
                    todoRepository.insert(TodoFixture.createRandomTodoOf(linkId = link.id!!, ownerId = ownerId))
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
                    suspend { setLinkPrivacyService.setPrivacy(loginId = publicLink.ownerId, linkId = publicLink.id!!, isPublic = true) }

                Then("공개 오류가 발생하고 이동과 메모 수정은 저장된다") {
                    val request = LinkFixture.createPatchLinkRequest(folderId = privateTarget.id, memo = memo)
                    patchLinkService.patchLink(publicLink.ownerId, publicLink.id!!, request).isPublic shouldBe false
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_PUBLIC_FOLDER_REQUIRED.message) { publish() }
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
                    linkRepository.findById(id)!!.folderId shouldBe publicTarget.id
                    linkRepository.findById(id)!!.turnsPublicAt shouldBe null
                    publicLinks.getPublicLinks(publicTarget.id!!, null, null, ScrollRequest()).contents shouldBe emptyList()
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
                    patchLinkService.patchLink(publicLink.ownerId, id, request).isPublic shouldBe false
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
                            LinkFixture.createPatchLinkRequest(folderId = folderId, memo = RandomFixture.randomSentenceWithMax(50)),
                        )

                    patch(null).isPublic shouldBe true
                    linkRepository.findById(id)!!.turnsPublicAt shouldBe publicLink.turnsPublicAt
                    patch(publicTarget.id).isPublic shouldBe true
                    linkRepository.findById(id)!!.turnsPublicAt shouldBe publicLink.turnsPublicAt
                    patch(privateTarget.id).isPublic shouldBe false
                    linkRepository.findById(id)!!.turnsPublicAt shouldBe null
                    publicLinks.getPublicLinks(publicTarget.id!!, null, null, ScrollRequest()).contents shouldBe emptyList()
                    patch(0).isPublic shouldBe false
                    linkRepository.findById(id)!!.folderId shouldBe null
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
            lateinit var firstTodo: Todo
            lateinit var secondTodo: Todo
            lateinit var otherUserTodo: Todo
            lateinit var otherLinkTodo: Todo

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
                    firstTodo =
                        todoRepository.insert(
                            TodoFixture.createRandomTodoOf(
                                linkId = link.id!!,
                                ownerId = user.id!!,
                                title = "first-todo",
                                reminderAt = RandomFixture.randomDateTime().toInstant().toKotlinInstant(),
                            ),
                        )
                    secondTodo =
                        todoRepository.insert(
                            TodoFixture
                                .createRandomTodoOf(
                                    linkId = link.id!!,
                                    ownerId = user.id!!,
                                    title = "second-todo",
                                ).complete(RandomFixture.randomDateTime().toInstant().toKotlinInstant()),
                        )
                    otherUserTodo =
                        todoRepository.insert(
                            TodoFixture.createRandomTodoOf(
                                linkId = otherLink.id!!,
                                ownerId = otherUser.id!!,
                            ),
                        )
                    val anotherOwnLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                    otherLinkTodo =
                        todoRepository.insert(
                            TodoFixture.createRandomTodoOf(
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
                    response.todos.shouldHaveSize(2)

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
                        listOf(link.title, link.url, newTags.joinToString(" "), link.summary.orEmpty(), newMemo).joinToString(" ")
                }
            }

            When("null 요청만 보내면") {
                val request = LinkFixture.createPatchLinkRequest()

                Then("아무 필드도 변경하지 않는다") {
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)
                    val actual = linkRepository.findById(link.id!!)
                    val actualTodos = todoRepository.findAllByLinkId(link.id!!)

                    response.folderId shouldBe link.folderId
                    response.memo shouldBe link.memo
                    response.tags shouldBe link.tags
                    response.todos.map { it.id } shouldContainExactly actualTodos.map { it.id!! }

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

            When("todos를 보내지 않으면") {
                val request =
                    LinkFixture.createPatchLinkRequest(
                        tags = listOf("patched"),
                    )

                Then("기존 todos를 유지한다") {
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)
                    val actualTodos = todoRepository.findAllByLinkId(link.id!!)

                    response.todos.map { it.id } shouldContainExactly actualTodos.map { it.id!! }
                    actualTodos.map { it.title } shouldContainExactly listOf(firstTodo.title, secondTodo.title)
                }
            }

            When("기존 todo 수정과 신규 todo 생성을 함께 하면") {
                Then("요청에 없는 기존 todo는 삭제하고 완료 상태는 유지한다") {
                    scheduleTodoNotificationService.createForTodo(firstTodo)
                    val updatedReminderAt = RandomFixture.pastDateTime(3, TimeUnit.DAYS).toInstant().toKotlinInstant()
                    val newReminderAt = RandomFixture.futureDateTime(3, TimeUnit.DAYS).toInstant().toKotlinInstant()
                    val repeatUntil = Clock.System.now().plus(30.days)
                    val request =
                        LinkFixture.createPatchLinkRequest(
                            todos =
                                listOf(
                                    LinkFixture.createPatchLinkTodoRequest(
                                        id = secondTodo.id,
                                        title = "patched-second",
                                        reminderAt = updatedReminderAt,
                                        repeatUntil = repeatUntil,
                                        repeatDays = listOf(RepeatDay.TUE),
                                        repeatTime = "18:20",
                                        repeatTimezone = "Asia/Seoul",
                                    ),
                                    LinkFixture.createPatchLinkTodoRequest(
                                        title = "new-todo",
                                        reminderAt = newReminderAt,
                                    ),
                                ),
                        )
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)
                    val actualTodos = todoRepository.findAllByLinkId(link.id!!)

                    actualTodos.shouldHaveSize(2)
                    actualTodos.map { it.title } shouldContainExactly listOf("patched-second", "new-todo")
                    actualTodos.first { it.id == secondTodo.id!! }.completedAt shouldBe secondTodo.completedAt
                    actualTodos.first { it.id == secondTodo.id!! }.reminderAt shouldNotBe updatedReminderAt
                    actualTodos.first { it.id == secondTodo.id!! }.repeatUntil.truncatedToSecond() shouldBe
                        repeatUntil.truncatedToSecond()
                    actualTodos.first { it.id == secondTodo.id!! }.repeatDays shouldBe listOf(RepeatDay.TUE)
                    actualTodos.first { it.id == secondTodo.id!! }.repeatTime.toString() shouldBe "18:20"
                    actualTodos.first { it.id == secondTodo.id!! }.repeatTimezone?.id shouldBe "Asia/Seoul"
                    todoRepository.findById(firstTodo.id!!) shouldBe null
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.TODO,
                            contextId = firstTodo.id!!,
                        ).size shouldBe 0

                    val newTodo = actualTodos.first { it.title == "new-todo" }
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.TODO,
                            contextId = newTodo.id!!,
                        ).single()
                        .willFireAt shouldBe newReminderAt

                    response.todos.map { it.title } shouldContainExactly listOf("patched-second", "new-todo")
                    response.todos
                        .first { it.id == secondTodo.id!! }
                        .repeatUntil
                        .truncatedToSecond() shouldBe
                        repeatUntil.truncatedToSecond()
                    response.todos.first { it.id == secondTodo.id!! }.repeatDays shouldBe listOf(RepeatDay.TUE)
                    response.todos.first { it.id == secondTodo.id!! }.repeatTime shouldBe "18:20"
                }
            }

            When("todos를 빈 리스트로 보내면") {
                val request =
                    LinkFixture.createPatchLinkRequest(
                        todos = emptyList(),
                    )

                Then("기존 todos를 모두 삭제한다") {
                    val response = patchLinkService.patchLink(user.id!!, link.id!!, request)

                    response.todos shouldBe emptyList()
                    todoRepository.findAllByLinkId(link.id!!) shouldBe emptyList()
                }
            }

            When("todo id가 중복되면") {
                val patch =
                    suspend {
                        val request =
                            LinkFixture.createPatchLinkRequest(
                                todos =
                                    listOf(
                                        LinkFixture.createPatchLinkTodoRequest(id = firstTodo.id, title = "first"),
                                        LinkFixture.createPatchLinkTodoRequest(id = firstTodo.id, title = "second"),
                                    ),
                            )
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_DUPLICATE_ID.message) {
                        patch()
                    }
                }
            }

            When("없는 todo id를 보내면") {
                val request =
                    LinkFixture.createPatchLinkRequest(
                        todos =
                            listOf(
                                LinkFixture.createPatchLinkTodoRequest(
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
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_NOT_FOUND.message) {
                        patch()
                    }
                }
            }

            When("다른 사용자 todo id를 보내면") {
                val patch =
                    suspend {
                        val request =
                            LinkFixture.createPatchLinkRequest(
                                todos =
                                    listOf(
                                        LinkFixture.createPatchLinkTodoRequest(
                                            id = otherUserTodo.id,
                                            title = "invalid",
                                        ),
                                    ),
                            )
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_DIFFERENT_OWNER.message) {
                        patch()
                    }
                }
            }

            When("다른 링크의 본인 todo id를 보내면") {
                val patch =
                    suspend {
                        val request =
                            LinkFixture.createPatchLinkRequest(
                                todos =
                                    listOf(
                                        LinkFixture.createPatchLinkTodoRequest(
                                            id = otherLinkTodo.id,
                                            title = "invalid",
                                        ),
                                    ),
                            )
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_DIFFERENT_LINK.message) {
                        patch()
                    }
                }
            }

            When("todo가 유효하지 않으면") {
                val patch =
                    suspend {
                        val request =
                            LinkFixture.createPatchLinkRequest(
                                memo = "patched-memo",
                                todos =
                                    listOf(
                                        LinkFixture.createPatchLinkTodoRequest(
                                            id = secondTodo.id,
                                            title = " ",
                                        ),
                                    ),
                            )
                        patchLinkService.patchLink(user.id!!, link.id!!, request)
                    }

                Then("링크와 todos 모두 수정되지 않는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_TITLE_BLANK.message) {
                        patch()
                    }

                    val actualLink = linkRepository.findById(link.id!!)
                    val actualTodos = todoRepository.findAllByLinkId(link.id!!)

                    actualLink shouldNotBe null
                    actualLink!!.memo shouldBe link.memo
                    actualTodos.map { it.title } shouldContainExactly listOf(firstTodo.title, secondTodo.title)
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
                                                LinkFixture.createRandomLinkOf(ownerId = owner.id!!, tags = listOf("before")),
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
                                                workModelId = null,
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
                                                workModelId = null,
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

        Given("공유 폴더에 링크를 저장한 사용자") {
            val versions = koinGet<LinkVersionRepository>()
            val members = koinGet<FolderMemberRepository>()

            var ownerId = 0L
            var memberId = 0L
            var otherId = 0L
            var folderId = 0L
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                memberId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                otherId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                folderId = folderRepository.insert(FolderFixture.createSharedFolderOf(ownerId)).id!!
                members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folderId, userId = memberId))
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = ownerId,
                            folderId = folderId,
                            thumbnailUrl = null,
                            sourceType = LinkFixture.randomRequestSourceType(),
                        ),
                    )
            }

            When("부분 수정으로 다른 공유 폴더로 이동하면") {
                Then("이전 폴더와 새 폴더의 멤버 버전이 오른다") {
                    val target = folderRepository.insert(FolderFixture.createSharedFolderOf(ownerId))
                    members.insertIfAbsent(FolderMemberFixture.createMember(folderId = target.id!!, userId = otherId))
                    patchLinkService.patchLink(ownerId, link.id!!, LinkFixture.createPatchLinkRequest(folderId = target.id))
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                    versions.findVersion(otherId) shouldBe 1L
                }
            }

            When("부분 수정으로 액션을 추가하면") {
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = LinkFixture.createPatchLinkRequest(todos = listOf(LinkFixture.createPatchLinkTodoRequest()))
                    patchLinkService.patchLink(ownerId, link.id!!, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("부분 수정으로 액션을 삭제하면") {
                beforeTest {
                    todoRepository.insert(TodoFixture.createRandomTodoOf(linkId = link.id!!, ownerId = ownerId))
                }
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = LinkFixture.createPatchLinkRequest(todos = emptyList())
                    patchLinkService.patchLink(ownerId, link.id!!, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("부분 수정으로 메모와 태그만 바꾸면") {
                Then("소유자와 멤버의 버전이 유지된다") {
                    val request =
                        LinkFixture.createPatchLinkRequest(
                            memo = RandomFixture.randomSentenceWithMax(100),
                            tags = listOf(RandomFixture.randomSentenceWithMax(10)),
                        )
                    patchLinkService.patchLink(ownerId, link.id!!, request)
                    versions.findVersion(ownerId) shouldBe 0L
                    versions.findVersion(memberId) shouldBe 0L
                }
            }
        }
    })
