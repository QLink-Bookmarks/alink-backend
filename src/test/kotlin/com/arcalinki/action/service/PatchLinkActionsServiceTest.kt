package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.dto.LinkDetailActionQuery
import com.arcalinki.action.dto.PatchLinkActionsRequest
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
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
import com.arcalinki.support.truncatedToSecond
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlin.time.Clock
import kotlin.time.Instant

class PatchLinkActionsServiceTest :
    BaseServiceTest({
        val service = koinGet<PatchLinkActionsService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val notificationRepository = koinGet<NotificationRepository>()
        val scheduleActionNotificationService = koinGet<ScheduleActionNotificationService>()

        Given("로그인 사용자의 링크, 지난 알림·반복·알림 없는 액션, 다른 링크의 액션") {
            var loginId = 0L
            var linkId = 0L
            lateinit var pastAction: Action
            lateinit var repeatingAction: Action
            lateinit var actionWithoutReminder: Action
            lateinit var otherLinkAction: Action
            lateinit var originalActions: List<LinkDetailActionQuery>
            lateinit var originalOtherLinkActions: List<LinkDetailActionQuery>
            lateinit var originalActionTimestamps: Map<Long?, Instant?>
            lateinit var originalNotificationTimestamps: Map<Long?, Instant?>

            suspend fun actionTimestamps(): Map<Long?, Instant?> =
                (actionRepository.findAllByLinkId(linkId) + actionRepository.findAllByLinkId(otherLinkAction.linkId))
                    .associate { it.id to it.updatedAt }

            suspend fun notificationTimestamps(actions: List<LinkDetailActionQuery>): Map<Long?, Instant?> =
                actions
                    .flatMap { notificationRepository.findByContext(NotificationContext.ACTION, it.id) }
                    .associate { it.id to it.updatedAt }

            suspend fun assertUnchanged() {
                val storedActions = actionRepository.findAllByLinkIdForLinkDetail(linkId)
                val storedOtherLinkActions = actionRepository.findAllByLinkIdForLinkDetail(otherLinkAction.linkId)

                storedActions shouldBe originalActions
                storedOtherLinkActions shouldBe originalOtherLinkActions
                actionTimestamps() shouldBe originalActionTimestamps
                notificationTimestamps(storedActions + storedOtherLinkActions) shouldBe originalNotificationTimestamps
            }

            beforeTest {
                loginId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                linkId =
                    linkRepository
                        .insert(LinkFixture.createRandomLinkOf(ownerId = loginId))
                        .id!!
                val otherLinkId =
                    linkRepository
                        .insert(LinkFixture.createRandomLinkOf(ownerId = loginId))
                        .id!!
                pastAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = linkId,
                            ownerId = loginId,
                            reminderAt = RandomFixture.randomPastInstant(),
                        ),
                    )
                repeatingAction =
                    actionRepository.insert(
                        ActionFixture
                            .createRepeatingActionOf(
                                linkId = linkId,
                                ownerId = loginId,
                            ).setNextReminder(
                                Clock.System
                                    .now(),
                            ),
                    )
                actionWithoutReminder =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(linkId = linkId, ownerId = loginId, reminderAt = null),
                    )
                otherLinkAction =
                    actionRepository.insert(
                        ActionFixture.createRandomActionOf(
                            linkId = otherLinkId,
                            ownerId = loginId,
                            reminderAt = RandomFixture.randomFutureInstantAfterTomorrow(),
                        ),
                    )

                listOf(
                    pastAction,
                    repeatingAction,
                    otherLinkAction,
                ).forEach { scheduleActionNotificationService.createForAction(it) }
                originalActions = actionRepository.findAllByLinkIdForLinkDetail(linkId)
                originalOtherLinkActions = actionRepository.findAllByLinkIdForLinkDetail(otherLinkId)
                originalActionTimestamps = actionTimestamps()
                originalNotificationTimestamps = notificationTimestamps(originalActions + originalOtherLinkActions)
            }

            When("하나를 삭제·하나를 수정·둘을 생성하면") {
                Then("요청한 변경만 저장되고 생성된 액션은 해당 링크와 로그인 사용자에 속한다") {
                    val update = ActionFixture.createUpdateLinkActionRequest(pastAction)
                    val creates = List(2) { ActionFixture.createLinkActionRequest() }
                    val request =
                        PatchLinkActionsRequest(
                            actionsToCreate = creates,
                            actionsToUpdate = listOf(update),
                            actionIdsToDelete = listOf(repeatingAction.id!!),
                        )

                    service.patchLinkActions(loginId, linkId, request)

                    actionRepository.findById(repeatingAction.id!!) shouldBe null
                    val stored = actionRepository.findAllByLinkId(linkId)
                    val updated = stored.single { it.id == pastAction.id }
                    updated.title shouldBe update.title
                    updated.reminderAt shouldBe update.reminderAt
                    val created = stored.filter { it.id != pastAction.id && it.id != actionWithoutReminder.id }
                    created
                        .map { it.title }
                        .sorted() shouldBe
                        creates
                            .map { it.title }
                            .sorted()
                    created.forEach {
                        it.linkId shouldBe linkId
                        it.ownerId shouldBe loginId
                    }
                    actionRepository
                        .findAllByLinkIdForLinkDetail(
                            linkId,
                        ).single { it.id == actionWithoutReminder.id } shouldBe
                        originalActions.single { it.id == actionWithoutReminder.id }
                    actionRepository.findAllByLinkIdForLinkDetail(otherLinkAction.linkId) shouldBe
                        originalOtherLinkActions
                }
            }

            When("삭제·수정·생성 항목에 알림이 있으면") {
                Then("삭제한 액션의 알림은 취소되고 수정한 알림과 생성한 알림이 예약된다") {
                    val update =
                        ActionFixture.createUpdateLinkActionRequest(
                            action = pastAction,
                            reminderAt =
                                RandomFixture
                                    .randomFutureInstantAfterTomorrow()
                                    .truncatedToSecond(),
                        )
                    val create =
                        ActionFixture.createLinkActionRequest(
                            reminderAt =
                                RandomFixture
                                    .randomFutureInstantAfterTomorrow()
                                    .truncatedToSecond(),
                        )
                    val request =
                        PatchLinkActionsRequest(
                            actionsToCreate = listOf(create),
                            actionsToUpdate = listOf(update),
                            actionIdsToDelete = listOf(repeatingAction.id!!),
                        )
                    notificationRepository
                        .findPendingByContext(
                            NotificationContext.ACTION,
                            repeatingAction.id!!,
                        ).single()
                        .willFireAt shouldBe
                        repeatingAction.reminderAt

                    service.patchLinkActions(loginId, linkId, request)

                    val created =
                        actionRepository.findAllByLinkId(linkId).single {
                            it.id != pastAction.id &&
                                it.id != actionWithoutReminder.id
                        }
                    notificationRepository.findPendingByContext(
                        NotificationContext.ACTION,
                        repeatingAction.id!!,
                    ) shouldBe
                        emptyList()
                    notificationRepository
                        .findPendingByContext(
                            NotificationContext.ACTION,
                            pastAction.id!!,
                        ).single()
                        .willFireAt shouldBe
                        update.reminderAt
                    notificationRepository
                        .findPendingByContext(
                            NotificationContext.ACTION,
                            created.id!!,
                        ).single()
                        .willFireAt shouldBe
                        create.reminderAt
                }
            }

            When("반복 액션을 추가하고 저장 응답을 받으면") {
                Then("생성 ID와 계산된 알림 시각을 포함한 전체 목록이 저장값과 같다") {
                    val create =
                        ActionFixture.createLinkActionRequest().copy(
                            repeatUntil = repeatingAction.repeatUntil,
                            repeatDays = repeatingAction.repeatDays,
                            repeatTime =
                                repeatingAction.repeatTime
                                    ?.toString(),
                            repeatTimezone =
                                repeatingAction.repeatTimezone
                                    ?.id,
                        )

                    val response =
                        service.patchLinkActions(
                            loginId,
                            linkId,
                            PatchLinkActionsRequest(actionsToCreate = listOf(create)),
                        )

                    val stored = actionRepository.findAllByLinkIdForLinkDetail(linkId)
                    val created = stored.single { action -> originalActions.none { it.id == action.id } }
                    response.actions shouldBe stored
                    response.actions
                        .map { it.id } shouldBe
                        stored
                            .map { it.id }
                            .sorted()
                    created.title shouldBe create.title
                    created.reminderAt
                        .shouldNotBeNull()
                }
            }

            When("지난 알림을 그대로 보내고 제목을 바꾸면") {
                Then("제목이 바뀌고 지난 알림 시각이 유지된다") {
                    val update = ActionFixture.createUpdateLinkActionRequest(pastAction)

                    service.patchLinkActions(loginId, linkId, PatchLinkActionsRequest(actionsToUpdate = listOf(update)))

                    val stored =
                        actionRepository
                            .findById(pastAction.id!!)
                            .shouldNotBeNull()
                    stored.title shouldBe update.title
                    stored.reminderAt shouldBe pastAction.reminderAt
                }
            }

            When("반복 액션의 반복 필드와 시간대를 그대로 보내고 제목을 바꾸면") {
                Then("제목이 바뀌고 반복 설정과 시간대가 유지된다") {
                    val update = ActionFixture.createUpdateLinkActionRequest(repeatingAction)

                    service.patchLinkActions(loginId, linkId, PatchLinkActionsRequest(actionsToUpdate = listOf(update)))

                    val stored =
                        actionRepository
                            .findById(repeatingAction.id!!)
                            .shouldNotBeNull()
                    stored.title shouldBe update.title
                    stored.repeatUntil shouldBe repeatingAction.repeatUntil
                    stored.repeatDays shouldBe repeatingAction.repeatDays
                    stored.repeatTime shouldBe repeatingAction.repeatTime
                    stored.repeatTimezone shouldBe repeatingAction.repeatTimezone
                }
            }

            When("반복 액션의 수정 항목에서 알림과 반복 필드를 생략하면") {
                Then("기존 알림과 반복 설정이 지워진다") {
                    val update =
                        ActionFixture.createUpdateLinkActionRequest(action = repeatingAction, reminderAt = null).copy(
                            repeatUntil = null,
                            repeatDays = null,
                            repeatTime = null,
                            repeatTimezone = null,
                        )

                    service.patchLinkActions(loginId, linkId, PatchLinkActionsRequest(actionsToUpdate = listOf(update)))

                    val stored =
                        actionRepository
                            .findById(repeatingAction.id!!)
                            .shouldNotBeNull()
                    stored.title shouldBe update.title
                    stored.hasRepeat shouldBe false
                    stored.reminderAt shouldBe null
                    stored.repeatUntil shouldBe null
                    stored.repeatDays shouldBe null
                    stored.repeatTime shouldBe null
                    stored.repeatTimezone shouldBe null
                }
            }

            When("세 목록을 모두 생략하면") {
                Then("액션과 알림은 그대로이고 현재 목록을 반환한다") {
                    val response = service.patchLinkActions(loginId, linkId, PatchLinkActionsRequest())

                    response.actions shouldBe originalActions
                    assertUnchanged()
                }
            }

            When("같은 수정 항목을 두 번 보내면") {
                Then("저장값이 한 번 보냈을 때와 같다") {
                    val update = ActionFixture.createUpdateLinkActionRequest(pastAction)
                    val request = PatchLinkActionsRequest(actionsToUpdate = listOf(update))

                    service.patchLinkActions(loginId, linkId, request)
                    val once = actionRepository.findAllByLinkIdForLinkDetail(linkId)
                    service.patchLinkActions(loginId, linkId, request)

                    once
                        .single { it.id == pastAction.id }
                        .title shouldBe update.title
                    actionRepository.findAllByLinkIdForLinkDetail(linkId) shouldBe once
                }
            }

            When("첫 수정은 유효하고 두 번째 수정의 제목이 공백이면") {
                val patch =
                    suspend {
                        val request =
                            PatchLinkActionsRequest(
                                actionsToCreate = listOf(ActionFixture.createLinkActionRequest()),
                                actionsToUpdate =
                                    listOf(
                                        ActionFixture.createUpdateLinkActionRequest(pastAction),
                                        ActionFixture.createUpdateLinkActionRequest(
                                            action = actionWithoutReminder,
                                            title = " ",
                                        ),
                                    ),
                                actionIdsToDelete = listOf(repeatingAction.id!!),
                            )
                        service.patchLinkActions(loginId, linkId, request)
                    }

                Then("두 번째 수정의 위치를 반환하고 액션과 알림은 그대로다") {
                    val exception =
                        shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_TITLE_BLANK.message) { patch() }

                    exception.target shouldBe "todosToUpdate[1]"
                    assertUnchanged()
                }
            }

            When("첫 생성 항목에 지난 알림을 보내면") {
                val patch =
                    suspend {
                        val create =
                            ActionFixture.createLinkActionRequest(
                                reminderAt = RandomFixture.randomPastInstant(),
                            )
                        val request =
                            PatchLinkActionsRequest(
                                actionsToCreate = listOf(create),
                                actionsToUpdate = listOf(ActionFixture.createUpdateLinkActionRequest(pastAction)),
                                actionIdsToDelete = listOf(repeatingAction.id!!),
                            )
                        service.patchLinkActions(loginId, linkId, request)
                    }

                Then("첫 생성 항목의 위치를 반환하고 액션과 알림은 그대로다") {
                    val exception =
                        shouldThrowWithMessage<BusinessException>(
                            ErrorCode.ACTION_REMINDER_AT_INVALID.message,
                        ) { patch() }

                    exception.target shouldBe "todosToCreate[0]"
                    assertUnchanged()
                }
            }

            When("다른 링크의 액션을 삭제하려 하면") {
                val patch =
                    suspend {
                        val request = PatchLinkActionsRequest(actionIdsToDelete = listOf(otherLinkAction.id!!))
                        service.patchLinkActions(loginId, linkId, request)
                    }

                Then("첫 삭제 대상이 없다는 오류를 반환하고 두 링크의 액션과 알림은 그대로다") {
                    val exception =
                        shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_NOT_FOUND.message) { patch() }

                    exception.target shouldBe "todoIdsToDelete[0]"
                    assertUnchanged()
                }
            }

            When("존재하지 않는 액션을 수정하려 하면") {
                val patch =
                    suspend {
                        val update =
                            ActionFixture
                                .createUpdateLinkActionRequest(
                                    pastAction,
                                ).copy(id = RandomFixture.randomId())
                        val request = PatchLinkActionsRequest(actionsToUpdate = listOf(update))
                        service.patchLinkActions(loginId, linkId, request)
                    }

                Then("첫 수정 대상이 없다는 오류를 반환하고 액션과 알림은 그대로다") {
                    val exception =
                        shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_NOT_FOUND.message) { patch() }

                    exception.target shouldBe "todosToUpdate[0]"
                    assertUnchanged()
                }
            }

            When("두 번째 삭제 ID는 다른 링크에 속하고 첫 생성 제목도 공백이면") {
                val patch =
                    suspend {
                        val request =
                            PatchLinkActionsRequest(
                                actionsToCreate = listOf(ActionFixture.createLinkActionRequest(title = " ")),
                                actionIdsToDelete = listOf(repeatingAction.id!!, otherLinkAction.id!!),
                            )
                        service.patchLinkActions(loginId, linkId, request)
                    }

                Then("먼저 판단한 두 번째 삭제 항목의 위치를 반환하고 액션과 알림은 그대로다") {
                    val exception =
                        shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_NOT_FOUND.message) { patch() }

                    exception.target shouldBe "todoIdsToDelete[1]"
                    assertUnchanged()
                }
            }

            When("한 요청의 수정 목록에 같은 액션 ID를 두 번 넣으면") {
                val patch =
                    suspend {
                        val update = ActionFixture.createUpdateLinkActionRequest(pastAction)
                        val request = PatchLinkActionsRequest(actionsToUpdate = listOf(update, update))
                        service.patchLinkActions(loginId, linkId, request)
                    }

                Then("항목 위치 없이 중복 오류를 반환하고 액션과 알림은 그대로다") {
                    val exception =
                        shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_DUPLICATE_ID.message) { patch() }

                    exception.target shouldBe null
                    assertUnchanged()
                }
            }

            When("한 요청의 삭제 목록에 같은 액션 ID를 두 번 넣으면") {
                val patch =
                    suspend {
                        val actionId = repeatingAction.id!!
                        val request = PatchLinkActionsRequest(actionIdsToDelete = listOf(actionId, actionId))
                        service.patchLinkActions(loginId, linkId, request)
                    }

                Then("항목 위치 없이 중복 오류를 반환하고 액션과 알림은 그대로다") {
                    val exception =
                        shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_DUPLICATE_ID.message) { patch() }

                    exception.target shouldBe null
                    assertUnchanged()
                }
            }

            When("같은 액션을 수정과 삭제에 함께 넣으면") {
                val patch =
                    suspend {
                        val request =
                            PatchLinkActionsRequest(
                                actionsToUpdate = listOf(ActionFixture.createUpdateLinkActionRequest(pastAction)),
                                actionIdsToDelete = listOf(pastAction.id!!),
                            )
                        service.patchLinkActions(loginId, linkId, request)
                    }

                Then("항목 위치 없이 중복 오류를 반환하고 액션과 알림은 그대로다") {
                    val exception =
                        shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_DUPLICATE_ID.message) { patch() }

                    exception.target shouldBe null
                    assertUnchanged()
                }
            }
        }

        Given("로그인 사용자와 존재하지 않는 링크") {
            var loginId = 0L
            val linkId = RandomFixture.randomId()

            beforeTest {
                loginId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
            }

            When("일괄 저장하면") {
                val patch = suspend { service.patchLinkActions(loginId, linkId, PatchLinkActionsRequest()) }

                Then("항목 위치 없이 링크 없음 오류를 반환한다") {
                    val exception =
                        shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_LINK_NOT_FOUND.message) { patch() }

                    exception.target shouldBe null
                }
            }
        }

        Given("존재하지 않는 로그인 사용자") {
            val loginId = RandomFixture.randomId()
            val linkId = RandomFixture.randomId()

            When("일괄 저장하면") {
                val patch = suspend { service.patchLinkActions(loginId, linkId, PatchLinkActionsRequest()) }

                Then("사용자 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_OWNER_NOT_FOUND.message) { patch() }
                }
            }
        }
    })
