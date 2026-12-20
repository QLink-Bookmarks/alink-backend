package com.akalinki.todo.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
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
import com.akalinki.support.truncatedToSecond
import com.akalinki.todo.domain.Todo
import com.akalinki.todo.dto.PatchTodoRequest
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.domain.User
import com.akalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

class PatchTodoServiceTest :
    BaseServiceTest({
        val service = koinGet<PatchTodoService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val todoRepository = koinGet<TodoRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val scheduleTodoNotificationService = koinGet<ScheduleTodoNotificationService>()

        Given("로그인 사용자의 반복 액션") {
            lateinit var todo: Todo

            beforeTest {
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                todo = todoRepository.insert(TodoFixture.createRepeatingTodoOf(linkId = link.id!!, ownerId = user.id!!))
            }

            When("제목만 보내면") {
                val request = PatchTodoRequest(title = RandomFixture.randomSentenceWithMax(50))

                Then("제목이 저장되고 기존 반복 설정과 시간대가 유지된다") {
                    service.patchTodo(todo.ownerId, todo.id!!, request)
                    val stored =
                        todoRepository
                            .findById(todo.id!!)
                            .shouldNotBeNull()

                    stored.title shouldBe request.title
                    stored.linkId shouldBe todo.linkId
                    stored.ownerId shouldBe todo.ownerId
                    stored.completedAt shouldBe todo.completedAt
                    stored.repeatUntil shouldBe todo.repeatUntil
                    stored.repeatDays shouldBe todo.repeatDays
                    stored.repeatTime shouldBe todo.repeatTime
                    stored.repeatTimezone shouldBe todo.repeatTimezone
                }
            }

            When("제목만 보내고 응답을 받으면") {
                val request = PatchTodoRequest(title = RandomFixture.randomSentenceWithMax(50))

                Then("알림 시각과 반복 시간대를 포함해 응답이 저장값과 같다") {
                    val response = service.patchTodo(todo.ownerId, todo.id!!, request)
                    val stored =
                        todoRepository
                            .findById(todo.id!!)
                            .shouldNotBeNull()

                    response.id shouldBe stored.id
                    response.title shouldBe stored.title
                    response.completedAt shouldBe stored.completedAt
                    response.reminderAt shouldBe
                        stored.reminderAt
                            .shouldNotBeNull()
                    response.repeatUntil shouldBe stored.repeatUntil
                    response.repeatDays shouldBe stored.repeatDays
                    response.repeatTime shouldBe
                        stored.repeatTime
                            ?.toString()
                    response.repeatTimezone shouldBe
                        stored.repeatTimezone
                            ?.id
                }
            }
        }

        Given("로그인 사용자의 지난 알림 액션") {
            lateinit var todo: Todo

            beforeTest {
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                val link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                todo =
                    todoRepository.insert(
                        TodoFixture.createRandomTodoOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                            reminderAt = RandomFixture.randomPastInstant(),
                        ),
                    )
                scheduleTodoNotificationService.createForTodo(todo)
            }

            When("제목만 보내면") {
                val request = PatchTodoRequest(title = RandomFixture.randomSentenceWithMax(50))

                Then("제목이 저장되고 지난 알림 시각이 유지된다") {
                    service.patchTodo(todo.ownerId, todo.id!!, request)
                    val stored =
                        todoRepository
                            .findById(todo.id!!)
                            .shouldNotBeNull()

                    stored.title shouldBe request.title
                    stored.reminderAt shouldBe todo.reminderAt
                }
            }

            When("알림을 미래 시각으로 바꾸면") {
                val reminderAt =
                    RandomFixture
                        .randomFutureInstantAfterTomorrow()
                        .truncatedToSecond()
                val request = PatchTodoRequest(reminderAt = reminderAt)

                Then("액션과 예약된 알림에 새 시각이 저장된다") {
                    service.patchTodo(todo.ownerId, todo.id!!, request)
                    val stored =
                        todoRepository
                            .findById(todo.id!!)
                            .shouldNotBeNull()
                    val pending = notificationRepository.findPendingByContext(NotificationContext.TODO, todo.id!!)

                    stored.reminderAt shouldBe reminderAt
                    pending
                        .single()
                        .willFireAt shouldBe reminderAt
                }
            }

            When("같은 알림 수정 요청을 두 번 보내면") {
                val reminderAt =
                    RandomFixture
                        .randomFutureInstantAfterTomorrow()
                        .truncatedToSecond()
                val request = PatchTodoRequest(reminderAt = reminderAt)

                Then("저장값은 한 번 보냈을 때와 같고 알림은 하나만 예약된다") {
                    service.patchTodo(todo.ownerId, todo.id!!, request)
                    val once =
                        todoRepository
                            .findAllByLinkIdForLinkDetail(todo.linkId)
                            .single()
                    service.patchTodo(todo.ownerId, todo.id!!, request)
                    val twice =
                        todoRepository
                            .findAllByLinkIdForLinkDetail(todo.linkId)
                            .single()
                    val pending = notificationRepository.findPendingByContext(NotificationContext.TODO, todo.id!!)

                    twice shouldBe once
                    once.reminderAt shouldBe reminderAt
                    pending
                        .single()
                        .willFireAt shouldBe reminderAt
                }
            }
        }

        Given("존재하지 않는 로그인 사용자") {
            val loginId = RandomFixture.randomId()
            val todoId = RandomFixture.randomId()

            When("부분 수정하면") {
                val patch = suspend { service.patchTodo(loginId, todoId, PatchTodoRequest()) }

                Then("사용자 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_OWNER_NOT_FOUND.message) {
                        patch()
                    }
                }
            }
        }

        Given("로그인 사용자와 존재하지 않는 액션") {
            lateinit var user: User
            val todoId = RandomFixture.randomId()

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("부분 수정하면") {
                val patch = suspend { service.patchTodo(user.id!!, todoId, PatchTodoRequest()) }

                Then("액션 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_NOT_FOUND.message) {
                        patch()
                    }
                }
            }
        }
    })
