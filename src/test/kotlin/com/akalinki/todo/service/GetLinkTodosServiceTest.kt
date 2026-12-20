package com.akalinki.todo.service

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.foldermember.repository.FolderMemberRepository
import com.akalinki.link.domain.Link
import com.akalinki.link.repository.LinkRepository
import com.akalinki.support.BaseServiceTest
import com.akalinki.support.fixture.FolderFixture
import com.akalinki.support.fixture.FolderMemberFixture
import com.akalinki.support.fixture.LinkFixture
import com.akalinki.support.fixture.RandomFixture
import com.akalinki.support.fixture.TodoFixture
import com.akalinki.support.fixture.UserFixture
import com.akalinki.support.koinGet
import com.akalinki.todo.domain.Todo
import com.akalinki.todo.dto.LinkDetailTodoQuery
import com.akalinki.todo.repository.TodoRepository
import com.akalinki.user.domain.User
import com.akalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe

class GetLinkTodosServiceTest :
    BaseServiceTest({
        val service = koinGet<GetLinkTodosService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val folderMemberRepository = koinGet<FolderMemberRepository>()
        val todoRepository = koinGet<TodoRepository>()

        fun Todo.toExpectedItem(): LinkDetailTodoQuery =
            LinkDetailTodoQuery(
                id = id!!,
                title = title,
                completedAt = completedAt,
                reminderAt = reminderAt,
                repeatUntil = repeatUntil,
                repeatDays = repeatDays,
                repeatTime = repeatTime?.toString(),
                repeatTimezone = repeatTimezone?.id,
            )

        Given("공유 폴더의 링크에 액션 여럿이 있고 다른 링크에도 액션이 있을 때") {
            lateinit var link: Link
            lateinit var owner: User
            lateinit var member: User
            lateinit var outsider: User

            beforeTest {
                owner = userRepository.insert(UserFixture.createRandomValidUser())
                member = userRepository.insert(UserFixture.createRandomValidUser())
                outsider = userRepository.insert(UserFixture.createRandomValidUser())
                val folder = folderRepository.insert(FolderFixture.createSharedFolderOf(owner.id!!))
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = folder.id!!, userId = member.id!!),
                )
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!, folderId = folder.id))

                val otherLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!))
                todoRepository.insert(TodoFixture.createRandomTodoOf(linkId = link.id!!, ownerId = owner.id!!))
                todoRepository.insert(TodoFixture.createRandomTodoOf(linkId = otherLink.id!!, ownerId = owner.id!!))
                todoRepository.insert(TodoFixture.createRepeatingTodoOf(linkId = link.id!!, ownerId = owner.id!!))
            }

            When("링크 주인이 조회하면") {
                Then("해당 링크의 모든 액션을 시간대와 함께 ID 오름차순으로 받는다") {
                    val response = service.getLinkTodos(owner.id!!, link.id!!)
                    val stored =
                        todoRepository
                            .findAllByLinkId(link.id!!)
                            .sortedBy { it.id }

                    response.todos.size shouldBe 2
                    response.todos shouldBe stored.map { it.toExpectedItem() }
                }
            }

            When("공유 폴더의 멤버가 조회하면") {
                Then("링크 주인의 액션을 모두 받는다") {
                    val response = service.getLinkTodos(member.id!!, link.id!!)
                    val stored =
                        todoRepository
                            .findAllByLinkId(link.id!!)
                            .sortedBy { it.id }

                    response.todos shouldBe stored.map { it.toExpectedItem() }
                }
            }

            When("공유 폴더의 멤버가 아닌 사용자가 조회하면") {
                val getTodos = suspend { service.getLinkTodos(outsider.id!!, link.id!!) }

                Then("링크 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_LINK_NOT_FOUND.message) {
                        getTodos()
                    }
                }
            }
        }

        Given("공유하지 않은 폴더에 있는 다른 사용자의 링크") {
            lateinit var link: Link
            lateinit var member: User

            beforeTest {
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                member = userRepository.insert(UserFixture.createRandomValidUser())
                val folder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(owner.id!!))
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = folder.id!!, userId = member.id!!),
                )
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!, folderId = folder.id))
                todoRepository.insert(TodoFixture.createRandomTodoOf(linkId = link.id!!, ownerId = owner.id!!))
            }

            When("주인이 아닌 사용자가 조회하면") {
                val getTodos = suspend { service.getLinkTodos(member.id!!, link.id!!) }

                Then("링크 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_LINK_NOT_FOUND.message) {
                        getTodos()
                    }
                }
            }
        }

        Given("액션이 없는 링크") {
            lateinit var link: Link

            beforeTest {
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!))
            }

            When("링크 주인이 조회하면") {
                Then("빈 목록을 받는다") {
                    val response = service.getLinkTodos(link.ownerId, link.id!!)

                    todoRepository.findAllByLinkId(link.id!!) shouldBe emptyList()
                    response.todos shouldBe emptyList()
                }
            }
        }

        Given("로그인 사용자와 존재하지 않는 링크") {
            lateinit var user: User
            val linkId = RandomFixture.randomId()

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("액션 목록을 조회하면") {
                val getTodos = suspend { service.getLinkTodos(user.id!!, linkId) }

                Then("링크 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_LINK_NOT_FOUND.message) {
                        getTodos()
                    }
                }
            }
        }

        Given("존재하지 않는 로그인 사용자") {
            val loginId = RandomFixture.randomId()
            val linkId = RandomFixture.randomId()

            When("액션 목록을 조회하면") {
                val getTodos = suspend { service.getLinkTodos(loginId, linkId) }

                Then("사용자 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.TODO_OWNER_NOT_FOUND.message) {
                        getTodos()
                    }
                }
            }
        }
    })
