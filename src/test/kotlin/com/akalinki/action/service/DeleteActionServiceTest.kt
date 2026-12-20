package com.akalinki.action.service

import com.akalinki.action.domain.Action
import com.akalinki.action.repository.ActionRepository
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.link.domain.Link
import com.akalinki.link.repository.LinkRepository
import com.akalinki.notification.domain.NotificationContext
import com.akalinki.notification.repository.NotificationRepository
import com.akalinki.notification.service.ScheduleActionNotificationService
import com.akalinki.support.BaseServiceTest
import com.akalinki.support.fixture.ActionFixture
import com.akalinki.support.fixture.LinkFixture
import com.akalinki.support.fixture.RandomFixture
import com.akalinki.support.fixture.UserFixture
import com.akalinki.support.koinGet
import com.akalinki.user.domain.User
import com.akalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe

class DeleteActionServiceTest :
    BaseServiceTest({
        val deleteActionService = koinGet<DeleteActionService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val scheduleActionNotificationService = koinGet<ScheduleActionNotificationService>()

        Given("할 일 삭제 서비스 테스트") {
            lateinit var user: User
            lateinit var otherUser: User
            lateinit var link: Link
            lateinit var otherUserLink: Link
            lateinit var action: Action
            lateinit var otherUserAction: Action

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!))
                otherUserLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = otherUser.id!!))
                action =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = link.id!!,
                            ownerId = user.id!!,
                        ),
                    )
                otherUserAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = otherUserLink.id!!,
                            ownerId = otherUser.id!!,
                        ),
                    )
            }

            When("본인 할 일 삭제를") {
                val delete =
                    suspend {
                        deleteActionService.deleteAction(user.id!!, action.id!!)
                    }

                Then("성공하고 조회에서 제외된다") {
                    val actionId = action.id!!
                    scheduleActionNotificationService.createForAction(action)

                    shouldNotThrow<BusinessException> {
                        delete()
                    }

                    actionRepository.findById(actionId) shouldBe null
                    notificationRepository
                        .findPendingByContext(
                            context = NotificationContext.ACTION,
                            contextId = actionId,
                        ).size shouldBe 0
                }
            }

            When("로그인 사용자가 없으면") {
                val invalidUserId = RandomFixture.randomId()
                val delete =
                    suspend {
                        deleteActionService.deleteAction(invalidUserId, action.id!!)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_OWNER_NOT_FOUND.message) {
                        delete()
                    }
                }
            }

            When("없는 할 일 삭제를") {
                val invalidActionId = RandomFixture.randomId()
                val delete =
                    suspend {
                        deleteActionService.deleteAction(user.id!!, invalidActionId)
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
                        deleteActionService.deleteAction(user.id!!, otherUserAction.id!!)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_DIFFERENT_OWNER.message) {
                        delete()
                    }
                }
            }
        }
    })
