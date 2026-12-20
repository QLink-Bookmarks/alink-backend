package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.link.domain.Link
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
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
