package com.akalinki.todo.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.link.domain.Link
import com.akalinki.link.repository.LinkRepository
import com.akalinki.notification.domain.NotificationContext
import com.akalinki.notification.repository.NotificationRepository
import com.akalinki.notification.service.ScheduleTodoNotificationService
import com.akalinki.support.BaseServiceTest
import com.akalinki.support.fixture.LinkFixture
import com.akalinki.support.fixture.RandomFixture
import com.akalinki.support.fixture.TodoFixture
import com.akalinki.support.fixture.UserFixture
import com.akalinki.support.koinGet
import com.akalinki.todo.domain.Todo
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.domain.User
import com.akalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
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
    })
