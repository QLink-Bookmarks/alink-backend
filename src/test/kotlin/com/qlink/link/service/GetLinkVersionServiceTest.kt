@file:OptIn(ExperimentalUuidApi::class)

package com.qlink.link.service

import com.qlink.ai.dto.AiSummaryCompletion
import com.qlink.ai.dto.AiSummaryRequest
import com.qlink.ai.repository.AiJobRepository
import com.qlink.ai.repository.AiProviderRepository
import com.qlink.ai.repository.AvailableModelRepository
import com.qlink.ai.repository.UserProviderRepository
import com.qlink.ai.service.UpdateLinkAiSummaryService
import com.qlink.ai.worker.service.CompleteAiSummaryService
import com.qlink.bookmarkimport.repository.BookmarkImportRepository
import com.qlink.bookmarkimport.service.CreateImportReversalService
import com.qlink.bookmarkimport.service.CreateImportService
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.folder.domain.Folder
import com.qlink.folder.dto.AcceptFolderInvitationRequest
import com.qlink.folder.dto.CreateFolderInvitationRequest
import com.qlink.folder.dto.CreateFolderRequest
import com.qlink.folder.dto.UpdateFolderRequest
import com.qlink.folder.repository.FolderRepository
import com.qlink.folder.service.AcceptFolderInvitationService
import com.qlink.folder.service.CreateFolderInvitationService
import com.qlink.folder.service.CreateFolderService
import com.qlink.folder.service.DeleteFolderMemberService
import com.qlink.folder.service.DeleteFolderService
import com.qlink.folder.service.TransferFolderOwnerService
import com.qlink.folder.service.UpdateFolderService
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.client.LinkPreviewResult
import com.qlink.link.domain.Link
import com.qlink.link.domain.LinkStatus
import com.qlink.link.repository.LinkRepository
import com.qlink.link.worker.service.FillLinkPreviewService
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.AiFixture
import com.qlink.support.fixture.FakeLinkPreviewSyncClient
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.FolderMemberFixture
import com.qlink.support.fixture.ImportRequestFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.LinkPreviewFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.TodoFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.insertAiContext
import com.qlink.support.koinGet
import com.qlink.todo.dto.CreateTodoRequest
import com.qlink.todo.repository.TodoRepository
import com.qlink.todo.service.CompleteTodoService
import com.qlink.todo.service.CreateTodoService
import com.qlink.todo.service.DeleteTodoService
import com.qlink.todo.service.UpdateTodoService
import com.qlink.user.repository.UserRepository
import com.qlink.user.service.DeleteAccountService
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import kotlin.uuid.ExperimentalUuidApi

class GetLinkVersionServiceTest :
    BaseServiceTest({
        val users = koinGet<UserRepository>()
        val folders = koinGet<FolderRepository>()
        val members = koinGet<FolderMemberRepository>()
        val links = koinGet<LinkRepository>()
        val todos = koinGet<TodoRepository>()
        val createLink = koinGet<CreateLinkService>()
        val createImport = koinGet<CreateImportService>()
        val createTodo = koinGet<CreateTodoService>()
        val deleteTodo = koinGet<DeleteTodoService>()
        val deleteFolder = koinGet<DeleteFolderService>()
        val deleteMember = koinGet<DeleteFolderMemberService>()
        val deleteAccount = koinGet<DeleteAccountService>()
        val updateFolder = koinGet<UpdateFolderService>()
        val updateLink = koinGet<UpdateLinkService>()
        val patchLink = koinGet<PatchLinkService>()
        val deleteLink = koinGet<DeleteLinkService>()
        val completeTodo = koinGet<CompleteTodoService>()
        val getVersion = koinGet<GetLinkVersionService>()

        suspend fun version(userId: Long): String = getVersion.getLinkVersion(userId).version

        suspend fun insertUser(): Long = users.insert(UserFixture.createRandomValidUser()).id!!

        suspend fun insertLink(
            ownerId: Long,
            folderId: Long? = null,
            status: LinkStatus = LinkStatus.C,
            modelId: Long? = null,
        ): Link =
            links.insert(
                LinkFixture.createRandomLinkOf(
                    ownerId = ownerId,
                    folderId = folderId,
                    thumbnailUrl = null,
                    sourceType = LinkFixture.randomRequestSourceType(),
                    status = status,
                    workModelId = modelId,
                ),
            )

        suspend fun insertTodo(
            link: Link,
            isCompleted: Boolean = false,
        ): Long =
            todos
                .insert(
                    TodoFixture.createRandomTodoOf(
                        linkId = link.id!!,
                        ownerId = link.ownerId,
                        reminderAt = null,
                        completedAt = if (isCompleted) RandomFixture.randomPastInstant() else null,
                    ),
                ).id!!

        suspend fun createTodoOn(link: Link) =
            createTodo.createTodo(
                loginId = link.ownerId,
                request = CreateTodoRequest(linkId = link.id!!, title = RandomFixture.randomSentenceWithMax(50)),
            )

        suspend fun changeUrl(link: Link) {
            val request = LinkFixture.createUpdateLinkRequestFrom(link).copy(url = RandomFixture.randomUrl())
            updateLink.updateLink(loginId = link.ownerId, linkId = link.id!!, request = request)
        }

        suspend fun rename(folder: Folder) {
            val request = UpdateFolderRequest(name = RandomFixture.randomSentenceWithMax(100), emoji = RandomFixture.randomEmoji())
            updateFolder.updateFolder(loginId = folder.ownerId, folderId = folder.id!!, request = request)
        }

        suspend fun setShared(
            folder: Folder,
            isShared: Boolean,
        ) {
            val request = UpdateFolderRequest(name = folder.name, emoji = folder.emoji, isShared = isShared)
            updateFolder.updateFolder(loginId = folder.ownerId, folderId = folder.id!!, request = request)
        }

        suspend fun addMember(
            folder: Folder,
            userId: Long,
        ) {
            members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = userId))
        }

        Given("링크도 폴더도 없는 로그인 사용자") {
            var userId = 0L
            var otherId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                otherId = insertUser()
            }

            When("값을 두 번 조회하면") {
                Then("같은 64자리 SHA-256 값을 반환한다") {
                    val before = version(userId)
                    before shouldMatch Regex("[0-9a-f]{64}")
                    version(userId) shouldBe before
                }
            }

            When("관계없는 사용자가 링크를 저장하면") {
                val change =
                    suspend {
                        createLink.createLink(otherId, LinkFixture.createValidLinkRequest())
                    }

                Then("버전이 그대로다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldBe before
                }
            }

            When("링크를 저장하면") {
                val change =
                    suspend {
                        createLink.createLink(userId, LinkFixture.createValidLinkRequest())
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("폴더를 만들면") {
                val change =
                    suspend {
                        val request = CreateFolderRequest(name = RandomFixture.randomSentenceWithMax(100))
                        koinGet<CreateFolderService>().createFolder(userId, request)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("북마크를 가져오면") {
                val change =
                    suspend {
                        createImport.createImport(userId, ImportRequestFixture.createImportRequest())
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }
        }

        Given("개인 폴더와 링크를 가진 로그인 사용자") {
            var userId = 0L
            lateinit var folder: Folder
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                folder = folders.insert(FolderFixture.createValidUnsharedFolder(userId))
                link = insertLink(ownerId = userId, folderId = folder.id)
            }

            When("링크 주소를 바꾸면") {
                val change =
                    suspend {
                        changeUrl(link)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("링크를 다른 개인 폴더로 옮기면") {
                lateinit var target: Folder
                beforeTest { target = folders.insert(FolderFixture.createValidUnsharedFolder(userId)) }

                val change =
                    suspend {
                        patchLink.patchLink(
                            loginId = userId,
                            linkId = link.id!!,
                            request = LinkFixture.createPatchLinkRequest(folderId = target.id),
                        )
                        links.findById(link.id!!)!!.folderId shouldBe target.id
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("AI 정리 결과가 링크를 다른 폴더로 옮기면") {
                lateinit var completion: AiSummaryCompletion
                var targetId = 0L

                beforeTest {
                    val target = folders.insert(FolderFixture.createValidUnsharedFolder(userId))
                    targetId = target.id!!
                    val (provider, model) = insertVersionAiContext(userId)
                    val pendingLink =
                        insertLink(
                            ownerId = userId,
                            folderId = folder.id,
                            status = LinkStatus.G,
                            modelId = model.id,
                        )
                    val job =
                        koinGet<AiJobRepository>().insert(
                            AiFixture.createPendingAiJobOf(link = pendingLink, userProviderId = provider.id!!, modelId = model.id!!),
                        )
                    val result = AiFixture.createAiSummaryCompletionOf(job = job, link = pendingLink, candidateFolderId = targetId)
                    completion = result.copy(response = result.response.copy(todos = emptyList()))
                }

                Then("폴더가 바뀌고 버전이 달라진다") {
                    val before = version(userId)
                    koinGet<CompleteAiSummaryService>().complete(completion)
                    links.findById(completion.snapshot.linkId)!!.folderId shouldBe targetId
                    version(userId) shouldNotBe before
                }
            }

            When("링크를 삭제하면") {
                val change =
                    suspend {
                        deleteLink.deleteLink(loginId = userId, linkId = link.id!!)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("폴더 이름과 이모지를 바꾸면") {
                val change =
                    suspend {
                        rename(folder)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("폴더를 링크와 함께 삭제하면") {
                val change =
                    suspend {
                        deleteFolder.deleteFolder(loginId = userId, folderId = folder.id!!, onDelete = "cascade")
                        links.findById(link.id!!) shouldBe null
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("폴더를 삭제하고 링크를 미분류로 옮기면") {
                val change =
                    suspend {
                        deleteFolder.deleteFolder(loginId = userId, folderId = folder.id!!, onDelete = "null")
                        links.findById(link.id!!)!!.folderId shouldBe null
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("링크에 액션을 추가하면") {
                val change =
                    suspend {
                        createTodoOn(link)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("액션을 완료하면") {
                var todoId = 0L
                beforeTest { todoId = insertTodo(link) }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    completeTodo.completeTodo(
                        loginId = userId,
                        todoId = todoId,
                        request = TodoFixture.createCompleteTodoRequest(isCompleted = true),
                    )
                    version(userId) shouldNotBe before
                }
            }

            When("완료한 액션을 되돌리면") {
                var todoId = 0L
                beforeTest { todoId = insertTodo(link, isCompleted = true) }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    completeTodo.completeTodo(
                        loginId = userId,
                        todoId = todoId,
                        request = TodoFixture.createCompleteTodoRequest(isCompleted = false),
                    )
                    version(userId) shouldNotBe before
                }
            }

            When("액션을 삭제하면") {
                var todoId = 0L
                beforeTest { todoId = insertTodo(link) }

                val change = suspend { deleteTodo.deleteTodo(loginId = userId, todoId = todoId) }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("액션을 다른 링크로 옮기면") {
                var todoId = 0L
                var targetId = 0L
                beforeTest {
                    todoId = insertTodo(link)
                    targetId = insertLink(ownerId = userId).id!!
                }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    koinGet<UpdateTodoService>().updateTodo(
                        loginId = userId,
                        todoId = todoId,
                        request = TodoFixture.createValidUpdateTodoRequest(linkId = targetId, reminderAt = null),
                    )
                    version(userId) shouldNotBe before
                }
            }

            When("링크의 미리보기가 채워지면") {
                val change =
                    suspend {
                        val client = koinGet<FakeLinkPreviewSyncClient>()
                        client.reset()
                        client.respond(LinkPreviewResult(thumbnailKey = LinkPreviewFixture.key(kind = "preview")))
                        koinGet<FillLinkPreviewService>().fill(link.id!!)
                        links.findById(link.id!!)!!.thumbnailUrl.shouldNotBeNull()
                    }

                Then("버전이 그대로다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldBe before
                }
            }
        }

        Given("북마크 가져오기를 마친 로그인 사용자") {
            var userId = 0L
            var importId = 0L
            var folderId = 0L
            var linkId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                val folder = ImportRequestFixture.createFolderRequest()
                val request =
                    ImportRequestFixture.createImportRequest(
                        folders = listOf(folder),
                        links = listOf(ImportRequestFixture.createLinkRequest(folderKey = folder.key)),
                    )
                importId = createImport.createImport(userId, request).id
                val imports = koinGet<BookmarkImportRepository>()
                folderId = imports.findFoldersByImportId(importId).single().folderId
                linkId = imports.findLinksByImportId(importId).single().linkId
            }

            When("가져온 링크와 폴더를 되돌리면") {
                val change =
                    suspend {
                        val request = ImportRequestFixture.createReversalRequest(linkIds = listOf(linkId), folderIds = listOf(folderId))
                        koinGet<CreateImportReversalService>().createReversal(loginId = userId, importId = importId, request = request)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }
        }

        Given("다른 사용자가 소유한 공유 폴더의 멤버인 로그인 사용자") {
            var userId = 0L
            var otherMemberId = 0L
            lateinit var folder: Folder
            lateinit var link: Link
            var todoId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                otherMemberId = insertUser()
                folder = folders.insert(FolderFixture.createSharedFolderOf(insertUser()))
                members.insertIfAbsent(FolderMemberFixture.createOwnerMember(folderId = folder.id!!, userId = folder.ownerId))
                addMember(folder = folder, userId = userId)
                addMember(folder = folder, userId = otherMemberId)
                link = insertLink(ownerId = otherMemberId, folderId = folder.id)
                todoId = insertTodo(link)
            }

            When("다른 멤버가 공유 폴더에 링크를 저장하면") {
                val change =
                    suspend {
                        createLink.createLink(otherMemberId, LinkFixture.createValidLinkRequest(folderId = folder.id))
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더의 자기 링크 주소를 바꾸면") {
                val change =
                    suspend {
                        changeUrl(link)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 자기 링크를 공유 폴더 밖으로 옮기면") {
                val change =
                    suspend {
                        patchLink.patchLink(
                            loginId = otherMemberId,
                            linkId = link.id!!,
                            request = LinkFixture.createPatchLinkRequest(folderId = 0L),
                        )
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더의 자기 링크를 삭제하면") {
                val change =
                    suspend {
                        deleteLink.deleteLink(loginId = otherMemberId, linkId = link.id!!)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더 링크에 액션을 추가하면") {
                val change =
                    suspend {
                        createTodoOn(link)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더 링크의 액션을 완료하면") {
                val change =
                    suspend {
                        completeTodo.completeTodo(
                            loginId = otherMemberId,
                            todoId = todoId,
                            request = TodoFixture.createCompleteTodoRequest(isCompleted = true),
                        )
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더 링크의 액션을 삭제하면") {
                val change =
                    suspend {
                        deleteTodo.deleteTodo(loginId = otherMemberId, todoId = todoId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 폴더 이름을 바꾸면") {
                val change =
                    suspend {
                        rename(folder)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 공유를 끄면") {
                val change =
                    suspend {
                        setShared(folder = folder, isShared = false)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 폴더를 삭제하면") {
                val change =
                    suspend {
                        deleteFolder.deleteFolder(loginId = folder.ownerId, folderId = folder.id!!, onDelete = "cascade")
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 사용자를 내보내면") {
                val change =
                    suspend {
                        deleteMember.deleteMember(loginId = folder.ownerId, folderId = folder.id!!, memberId = userId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("사용자가 스스로 나가면") {
                val change =
                    suspend {
                        deleteMember.deleteMember(loginId = userId, folderId = folder.id!!, memberId = userId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 다른 멤버에게 소유권을 넘기면") {
                val change =
                    suspend {
                        koinGet<TransferFolderOwnerService>().transferOwner(
                            loginId = folder.ownerId,
                            folderId = folder.id!!,
                            ownerId = otherMemberId,
                        )
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 탈퇴하면") {
                val change =
                    suspend {
                        deleteAccount.deleteAccount(folder.ownerId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("공유 폴더에 링크를 남긴 다른 멤버가 탈퇴하면") {
                val change =
                    suspend {
                        deleteAccount.deleteAccount(otherMemberId)
                        links.findById(link.id!!) shouldBe null
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("관계없는 사용자가 자기 링크와 액션을 바꾸면") {
                lateinit var unrelatedLink: Link
                var unrelatedTodoId = 0L

                beforeTest {
                    unrelatedLink = insertLink(ownerId = insertUser())
                    unrelatedTodoId = insertTodo(unrelatedLink)
                }

                Then("버전이 그대로다") {
                    val before = version(userId)
                    changeUrl(unrelatedLink)
                    completeTodo.completeTodo(
                        loginId = unrelatedLink.ownerId,
                        todoId = unrelatedTodoId,
                        request = TodoFixture.createCompleteTodoRequest(isCompleted = true),
                    )
                    version(userId) shouldBe before
                }
            }
        }

        Given("공유 폴더에 초대받은 로그인 사용자") {
            var userId = 0L
            var folderId = 0L
            lateinit var request: AcceptFolderInvitationRequest

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                val ownerId = insertUser()
                folderId = folders.insert(FolderFixture.createSharedFolderOf(ownerId)).id!!
                insertLink(ownerId = ownerId, folderId = folderId)
                val invitation =
                    koinGet<CreateFolderInvitationService>()
                        .createInvitation(ownerId, folderId, CreateFolderInvitationRequest())
                        .invitation
                request = AcceptFolderInvitationRequest(invitation)
            }

            When("초대를 수락하면") {
                val change =
                    suspend {
                        koinGet<AcceptFolderInvitationService>().acceptInvitation(loginId = userId, folderId = folderId, request = request)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }
        }

        Given("공유 폴더를 나간 뒤 자기 링크를 남긴 로그인 사용자") {
            var userId = 0L
            lateinit var folder: Folder
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                folder = folders.insert(FolderFixture.createSharedFolderOf(insertUser()))
                addMember(folder = folder, userId = userId)
                link = insertLink(ownerId = userId, folderId = folder.id)
                deleteMember.deleteMember(loginId = userId, folderId = folder.id!!, memberId = userId)
            }

            When("소유자가 그 폴더 이름을 바꾸면") {
                val change =
                    suspend {
                        rename(folder)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("넘겨받을 멤버가 없는 소유자가 탈퇴해 폴더가 지워지면") {
                val change =
                    suspend {
                        deleteAccount.deleteAccount(folder.ownerId)
                        folders.findById(folder.id!!) shouldBe null
                        links.findById(link.id!!)!!.folderId shouldBe null
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("남은 멤버가 그 폴더에 링크를 저장하면") {
                var remainingMemberId = 0L

                beforeTest {
                    remainingMemberId = insertUser()
                    addMember(folder = folder, userId = remainingMemberId)
                }

                Then("버전이 그대로다") {
                    val before = version(userId)
                    createLink.createLink(remainingMemberId, LinkFixture.createValidLinkRequest(folderId = folder.id))
                    version(userId) shouldBe before
                }
            }
        }

        Given("공유를 끈 폴더에 이전 멤버 행과 링크가 남아 있는 소유자") {
            var userId = 0L
            var formerMemberId = 0L
            lateinit var folder: Folder
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                formerMemberId = insertUser()
                folder = folders.insert(FolderFixture.createSharedFolderOf(userId))
                addMember(folder = folder, userId = formerMemberId)
                link = insertLink(ownerId = formerMemberId, folderId = folder.id)
                setShared(folder = folder, isShared = false)
            }

            When("이전 멤버가 폴더에 남긴 자기 링크의 주소를 바꾸면") {
                lateinit var request: AiSummaryRequest

                beforeTest {
                    val (provider, model) = insertVersionAiContext(formerMemberId)
                    request =
                        AiSummaryRequest(
                            id = link.id,
                            userProviderId = provider.id!!,
                            modelId = model.id!!,
                            url = RandomFixture.randomUrl(),
                        )
                }

                Then("링크의 폴더는 유지되고 소유자의 버전이 그대로다") {
                    val before = version(userId)
                    koinGet<UpdateLinkAiSummaryService>().updateLinkAiSummary(formerMemberId, request)
                    withTimeout(1_000) { koinGet<Channel<Long>>().receive() }
                    val updated = links.findById(link.id!!)!!
                    updated.folderId shouldBe folder.id
                    updated.url shouldBe request.url
                    version(userId) shouldBe before
                }
            }

            When("소유자가 공유를 다시 켜면") {
                val change =
                    suspend {
                        setShared(folder = folder, isShared = true)
                    }

                Then("버전이 달라진다") {
                    val before = version(formerMemberId)
                    shouldNotThrow<BusinessException> { change() }
                    version(formerMemberId) shouldNotBe before
                }
            }
        }

        Given("존재하지 않는 사용자") {
            When("값을 조회하면") {
                val read = suspend { version(RandomFixture.randomId()) }

                Then("사용자 없음 오류가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) { read() }
                }
            }
        }
    })

private suspend fun insertVersionAiContext(userId: Long) =
    insertAiContext(
        userId = userId,
        aiProviderRepository = koinGet<AiProviderRepository>(),
        availableModelRepository = koinGet<AvailableModelRepository>(),
        userProviderRepository = koinGet<UserProviderRepository>(),
    )
