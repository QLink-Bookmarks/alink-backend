package com.qlink.todo.service

import com.qlink.common.error.BusinessException
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.FolderMemberFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.TodoFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.todo.dto.CreateTodoRequest
import com.qlink.todo.repository.TodoRepository
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class TodoLinkVersionServiceTest :
    BaseServiceTest({
        val versions = koinGet<LinkVersionRepository>()
        val users = koinGet<UserRepository>()
        val folders = koinGet<FolderRepository>()
        val members = koinGet<FolderMemberRepository>()
        val links = koinGet<LinkRepository>()
        val todos = koinGet<TodoRepository>()

        Given("공유 폴더에 저장된 링크와 액션") {
            var ownerId = 0L
            var memberId = 0L
            var sharedLinkId = 0L
            var privateLinkId = 0L
            var openTodoId = 0L
            var completedTodoId = 0L
            var privateTodoId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = users.insert(UserFixture.createRandomValidUser()).id!!
                memberId = users.insert(UserFixture.createRandomValidUser()).id!!
                val folder = folders.insert(FolderFixture.createSharedFolderOf(ownerId))
                members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = memberId))
                sharedLinkId = links.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = folder.id)).id!!
                privateLinkId = links.insert(LinkFixture.createRandomLinkOf(ownerId)).id!!
                openTodoId = todos.insert(TodoFixture.createRandomTodoOf(linkId = sharedLinkId, ownerId = ownerId, reminderAt = null)).id!!
                completedTodoId = todos.insert(TodoFixture.createOverdueCompletedTodoOf(linkId = sharedLinkId, ownerId = ownerId)).id!!
                privateTodoId =
                    todos.insert(TodoFixture.createRandomTodoOf(linkId = privateLinkId, ownerId = ownerId, reminderAt = null)).id!!
            }

            When("공유 폴더 링크에 액션을 생성하면") {
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = CreateTodoRequest(linkId = sharedLinkId, title = RandomFixture.randomSentenceWithMax(50))
                    koinGet<CreateTodoService>().createTodo(ownerId, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("미완료 액션을 완료하면") {
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = TodoFixture.createCompleteTodoRequest(isCompleted = true)
                    koinGet<CompleteTodoService>().completeTodo(ownerId, openTodoId, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("완료한 액션을 미완료로 바꾸면") {
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = TodoFixture.createCompleteTodoRequest(isCompleted = false)
                    koinGet<CompleteTodoService>().completeTodo(ownerId, completedTodoId, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("완료한 액션을 다시 완료하면") {
                Then("소유자와 멤버의 버전이 유지된다") {
                    val request = TodoFixture.createCompleteTodoRequest(isCompleted = true)
                    koinGet<CompleteTodoService>().completeTodo(ownerId, completedTodoId, request)
                    versions.findVersion(ownerId) shouldBe 0L
                    versions.findVersion(memberId) shouldBe 0L
                }
            }

            When("공유 폴더 링크의 액션을 삭제하면") {
                val action =
                    suspend {
                        koinGet<DeleteTodoService>().deleteTodo(ownerId, openTodoId)
                    }
                Then("소유자와 멤버의 버전이 오른다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("없는 액션을 삭제하면") {
                val action =
                    suspend {
                        koinGet<DeleteTodoService>().deleteTodo(ownerId, RandomFixture.randomId())
                    }
                Then("소유자의 버전이 유지된다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(ownerId) shouldBe 0L
                }
            }

            When("액션을 공유 폴더에 있는 링크로 옮기면") {
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = TodoFixture.createValidUpdateTodoRequest(linkId = sharedLinkId, reminderAt = null)
                    koinGet<UpdateTodoService>().updateTodo(ownerId, privateTodoId, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("액션 제목만 바꾸면") {
                Then("소유자의 버전이 유지된다") {
                    val request = TodoFixture.createValidUpdateTodoRequest(linkId = privateLinkId, reminderAt = null)
                    koinGet<UpdateTodoService>().updateTodo(ownerId, privateTodoId, request)
                    versions.findVersion(ownerId) shouldBe 0L
                }
            }
        }
    })
