package com.qlink.todo.service

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.domain.Link
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkVersionRepository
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
import com.qlink.support.koinGet
import com.qlink.todo.domain.Todo
import com.qlink.todo.repository.TodoRepository
import com.qlink.user.domain.User
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class DeleteTodoServiceTest :
    BaseServiceTest({
        val deleteTodoService = koinGet<DeleteTodoService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val todoRepository = koinGet<TodoRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val scheduleTodoNotificationService = koinGet<ScheduleTodoNotificationService>()

        Given("할 일 삭제 서비스 테스트") {
            lateinit var user: User
            lateinit var otherUser: User
            lateinit var link: Link
            lateinit var otherUserLink: Link
            lateinit var todo: Todo
            lateinit var otherUserTodo: Todo

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                otherUserLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = otherUser.id!!))
                todo =
                    todoRepository.insert(
                        TodoFixture.createRandomTodoOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                        ),
                    )
                otherUserTodo =
                    todoRepository.insert(
                        TodoFixture.createRandomTodoOf(
                            linkId = otherUserLink.id!!,
                            ownerId = otherUser.id!!,
                        ),
                    )
            }

            When("본인 할 일 삭제를") {
                val delete =
                    suspend {
                        deleteTodoService.deleteTodo(user.id!!, todo.id!!)
                    }

                Then("성공하고 조회에서 제외된다") {
                    val todoId = todo.id!!
                    scheduleTodoNotificationService.createForTodo(todo)

                    shouldNotThrow<BusinessException> {
                        delete()
                    }

                    todoRepository.findById(todoId) shouldBe null
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.TODO,
                            contextId = todoId,
                        ).size shouldBe 0
                }
            }

            When("로그인 사용자가 없으면") {
                val invalidUserId = RandomFixture.randomId()
                val delete =
                    suspend {
                        deleteTodoService.deleteTodo(invalidUserId, todo.id!!)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_OWNER_NOT_FOUND.message) {
                        delete()
                    }
                }
            }

            When("없는 할 일 삭제를") {
                val invalidTodoId = RandomFixture.randomId()
                val delete =
                    suspend {
                        deleteTodoService.deleteTodo(user.id!!, invalidTodoId)
                    }

                Then("성공한다") {
                    shouldNotThrow<BusinessException> {
                        delete()
                    }
                }
            }

            When("다른 사용자의 할 일 삭제를") {
                val delete =
                    suspend {
                        deleteTodoService.deleteTodo(user.id!!, otherUserTodo.id!!)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_DIFFERENT_OWNER.message) {
                        delete()
                    }
                }
            }
        }

        Given("공유 폴더 링크에 액션을 저장한 사용자") {
            val versions = koinGet<LinkVersionRepository>()
            val folders = koinGet<FolderRepository>()
            val members = koinGet<FolderMemberRepository>()

            var ownerId = 0L
            var memberId = 0L
            var openTodoId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                memberId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                val folder = folders.insert(FolderFixture.createSharedFolderOf(ownerId))
                members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = memberId))
                val sharedLinkId = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = folder.id)).id!!
                openTodoId =
                    todoRepository.insert(TodoFixture.createRandomTodoOf(linkId = sharedLinkId, ownerId = ownerId, reminderAt = null)).id!!
            }

            When("공유 폴더 링크의 액션을 삭제하면") {
                val action =
                    suspend {
                        deleteTodoService.deleteTodo(ownerId, openTodoId)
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
                        deleteTodoService.deleteTodo(ownerId, RandomFixture.randomId())
                    }
                Then("소유자의 버전이 유지된다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(ownerId) shouldBe 0L
                }
            }
        }
    })
