package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.domain.ActionOrderKey
import com.arcalinki.action.domain.ActionSort
import com.arcalinki.action.domain.ActionStatus
import com.arcalinki.action.domain.RepeatDay
import com.arcalinki.action.dto.ActionReminderFilter
import com.arcalinki.action.dto.ActionSearchCursor
import com.arcalinki.action.dto.ActionSearchCursorValue
import com.arcalinki.action.dto.GetActionsContentResponse
import com.arcalinki.action.dto.SearchActionsQuery
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.action.repository.table.Actions
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.scroll.Base64CursorCodec
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.common.scroll.ScrollResponse
import com.arcalinki.common.search.SearchCursorCodec
import com.arcalinki.common.search.SearchOrder
import com.arcalinki.common.search.SortCursor
import com.arcalinki.common.search.SortDirection
import com.arcalinki.link.domain.Link
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.getMemberActions
import com.arcalinki.support.koinGet
import com.arcalinki.support.truncatedToSecond
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.update
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

class GetActionsServiceTest :
    BaseServiceTest({
        val getActionsService = koinGet<GetActionsService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val actionRepository = koinGet<ActionRepository>()

        suspend fun insertAction(
            linkId: Long,
            ownerId: Long,
            title: String,
            reminderAt: Instant? = null,
            repeatUntil: Instant? = null,
            repeatDays: List<RepeatDay>? = null,
            repeatTime: LocalTime? = null,
            repeatTimezone: java.time.ZoneId? = null,
            completedAt: Instant? = null,
        ) = actionRepository.insert(
            ActionFixture.createRandomActionOf(
                linkId = linkId,
                ownerId = ownerId,
                title = title,
                reminderAt = reminderAt,
                repeatUntil = repeatUntil,
                repeatDays = repeatDays,
                repeatTime = repeatTime,
                repeatTimezone = repeatTimezone,
                completedAt = completedAt,
            ),
        )

        suspend fun getActions(
            ownerId: Long,
            status: String? = null,
            orderKey: String? = null,
            order: String? = null,
            cursor: String? = null,
            size: Int = 50,
            isCompleted: Boolean? = null,
            reminderAt: String? = null,
        ) = getActionsService.getMemberActions(
            loginId = ownerId,
            status = status,
            orderKey = orderKey,
            order = order,
            scrollRequest = ScrollRequest(cursor = cursor, size = size),
            isCompleted = isCompleted,
            reminderAt = reminderAt,
        )

        suspend fun allPages(
            ownerId: Long,
            orderKey: String? = null,
            order: String? = null,
            size: Int,
        ): List<List<Long>> {
            val pages = mutableListOf<List<Long>>()
            var cursor: String? = null
            do {
                val page =
                    getActions(ownerId = ownerId, orderKey = orderKey, order = order, cursor = cursor, size = size)
                pages += page.ids()
                cursor = page.nextCursor
            } while (cursor != null)
            return pages
        }

        suspend fun insertOwner(): ActionOwner {
            val owner = userRepository.insert(UserFixture.createRandomValidUser())
            val ownerLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = owner.id!!))

            return ActionOwner(userId = owner.id!!, linkId = ownerLink.id!!)
        }

        suspend fun insertActionOf(
            owner: ActionOwner,
            reminderAt: Instant? = null,
            completedAt: Instant? = null,
            repeatUntil: Instant? = null,
            createdAt: Instant? = null,
        ): Long {
            val action =
                actionRepository.insert(
                    ActionFixture.createRandomActionOf(
                        linkId = owner.linkId,
                        ownerId = owner.userId,
                        reminderAt = reminderAt,
                        completedAt = completedAt,
                        repeatUntil = repeatUntil,
                        repeatDays = repeatUntil?.let { listOf(RepeatDay.MON) },
                        repeatTime = repeatUntil?.let { LocalTime.of(9, 0) },
                    ),
                )
            createdAt?.let { updateCreatedAt(actionId = action.id!!, createdAt = it) }

            return action.id!!
        }

        suspend fun insertMixedActions(): MixedActions {
            val owner = insertOwner()
            val now =
                Clock.System
                    .now()
            val base = RandomFixture.randomPastInstant()

            suspend fun insertAt(
                createdHours: Int,
                reminderAt: Instant? = null,
                completedAt: Instant? = null,
                repeatUntil: Instant? = null,
            ): Long =
                insertActionOf(
                    owner = owner,
                    reminderAt = reminderAt,
                    completedAt = completedAt,
                    repeatUntil = repeatUntil,
                    createdAt = base + createdHours.hours,
                )

            return MixedActions(
                ownerId = owner.userId,
                noReminder = insertAt(createdHours = 3),
                overdue = insertAt(createdHours = 0, reminderAt = now - 2.hours),
                upcoming = insertAt(createdHours = 6, reminderAt = now + 2.hours),
                upcomingLater = insertAt(createdHours = 1, reminderAt = now + 5.hours),
                completedEarlier =
                    insertAt(
                        createdHours = 5,
                        reminderAt = now - 30.hours,
                        completedAt = now - 20.hours,
                    ),
                completedLater = insertAt(createdHours = 2, completedAt = now - 10.hours),
                repeatOverdue = insertAt(createdHours = 4, reminderAt = now - 1.hours, repeatUntil = now + 30.days),
                repeatEnded = insertAt(createdHours = 7, repeatUntil = now - 1.days),
            )
        }

        Given("기한이 지났거나 임박한 액션과 오늘의 액션 범위 밖의 액션을 가진 사용자") {
            val now =
                Clock.System
                    .now()
                    .truncatedToSecond()!!
            lateinit var owner: ActionOwner
            var overdue = 0L
            var dueSoon = 0L
            var later = 0L

            beforeTest {
                owner = insertOwner()
                overdue = insertActionOf(owner = owner, reminderAt = now - 1.hours)
                dueSoon = insertActionOf(owner = owner, reminderAt = now + 1.hours)
                later = insertActionOf(owner = owner, reminderAt = now + 25.hours)
                insertActionOf(owner = owner, reminderAt = null)
                insertActionOf(owner = owner, reminderAt = now - 2.hours, completedAt = now - 1.hours)
            }

            When("reminderAt=due로 조회하면") {
                Then("기한이 지났거나 24시간 안인 미완료 액션만 반환한다") {
                    getActions(ownerId = owner.userId, reminderAt = "DuE").ids() shouldContainExactlyInAnyOrder
                        listOf(overdue, dueSoon)
                }
            }

            When("reminderAt=due를 알림 시각 오름차순으로 조회하면") {
                Then("기한이 이른 액션을 먼저 반환한다") {
                    getActions(
                        ownerId = owner.userId,
                        reminderAt = "due",
                        isCompleted = false,
                        orderKey = "reminder_at",
                        order = "asc",
                    ).ids() shouldContainExactly listOf(overdue, dueSoon)
                }
            }

            When("조회 시각부터 정확히 24시간 뒤인 액션이 있으면") {
                beforeTest { insertActionOf(owner = owner, reminderAt = now + 24.hours) }

                Then("due 필터에서 24시간 경계의 액션을 제외한다") {
                    val fixedTimeRepository =
                        object : ActionRepository by actionRepository {
                            override suspend fun search(
                                ownerId: Long,
                                query: String?,
                                sort: ActionSort,
                                cursor: ActionSearchCursor?,
                                size: Int,
                                status: ActionStatus?,
                                isCompleted: Boolean?,
                                reminderAt: ActionReminderFilter?,
                                now: Instant,
                            ): List<SearchActionsQuery> =
                                actionRepository.search(
                                    ownerId = ownerId,
                                    query = query,
                                    sort = sort,
                                    cursor = cursor,
                                    size = size,
                                    status = status,
                                    isCompleted = isCompleted,
                                    reminderAt = reminderAt,
                                    now = fixedNow,
                                )

                            private val fixedNow = now
                        }
                    val fixedTimeApplication =
                        koinApplication {
                            modules(
                                module {
                                    single {
                                        GetActionsService(
                                            tx = koinGet(),
                                            actionRepository = fixedTimeRepository,
                                            userRepository = userRepository,
                                        )
                                    }
                                },
                            )
                        }
                    try {
                        koinGet<GetActionsService>(fixedTimeApplication.koin)
                            .getActions(
                                loginId = owner.userId,
                                scrollRequest = ScrollRequest(),
                                isCompleted = null,
                                reminderAt = "due",
                            ).ids() shouldContainExactlyInAnyOrder listOf(overdue, dueSoon)
                    } finally {
                        fixedTimeApplication.close()
                    }
                }
            }

            When("기존 overdue와 upcoming 필터로 조회하면") {
                Then("overdue는 지난 액션, upcoming은 상한 없이 남은 액션을 반환한다") {
                    getActions(ownerId = owner.userId, reminderAt = "overdue").ids() shouldContainExactly
                        listOf(overdue)
                    getActions(ownerId = owner.userId, reminderAt = "upcoming").ids() shouldContainExactlyInAnyOrder
                        listOf(dueSoon, later)
                }
            }
        }

        Given("할 일 목록 조회 서비스 테스트") {
            lateinit var user: User
            lateinit var link: Link

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = user.id!!,
                            thumbnailUrl = RandomFixture.randomPreviewUrl(),
                            faviconUrl = RandomFixture.randomPreviewUrl(kind = "favicon"),
                        ),
                    )
            }

            When("최신순 목록 조회를") {
                val expectedLinkId = link.id!!
                val expectedLinkUrl = link.url
                val expectedLinkTitle = link.title
                val first = insertAction(linkId = link.id!!, ownerId = user.id!!, title = "first action")
                val second = insertAction(linkId = link.id!!, ownerId = user.id!!, title = "second action")
                val actual =
                    getActionsService.getMemberActions(
                        loginId = user.id!!,
                        order = "latest",
                        scrollRequest = ScrollRequest(size = 50),
                        isCompleted = null,
                        reminderAt = null,
                    )

                Then("링크 요약 정보와 함께 반환한다") {
                    actual.isEmpty shouldBe false
                    actual.hasNext shouldBe false
                    actual.nextCursor shouldBe null
                    actual.contents
                        .map { it.id } shouldContainExactly listOf(second.id!!, first.id!!)
                    actual.contents
                        .first()
                        .linkId shouldBe expectedLinkId
                    actual.contents
                        .first()
                        .linkUrl shouldBe expectedLinkUrl
                    actual.contents
                        .first()
                        .linkTitle shouldBe expectedLinkTitle
                    val storedLink = linkRepository.findById(expectedLinkId)!!
                    actual.contents
                        .first()
                        .linkThumbnailUrl shouldBe storedLink.thumbnailUrl
                    actual.contents
                        .first()
                        .linkFaviconUrl shouldBe storedLink.faviconUrl
                }
            }

            When("커서 기반 다음 페이지 조회를") {
                val first = insertAction(linkId = link.id!!, ownerId = user.id!!, title = "first action")
                val second = insertAction(linkId = link.id!!, ownerId = user.id!!, title = "second action")
                val firstPage =
                    getActionsService.getMemberActions(
                        loginId = user.id!!,
                        order = "latest",
                        scrollRequest = ScrollRequest(size = 1),
                        isCompleted = null,
                        reminderAt = null,
                    )
                val secondPage =
                    getActionsService.getMemberActions(
                        loginId = user.id!!,
                        order = "latest",
                        scrollRequest = ScrollRequest(cursor = firstPage.nextCursor, size = 1),
                        isCompleted = null,
                        reminderAt = null,
                    )

                Then("다음 할 일부터 반환한다") {
                    firstPage.contents
                        .map { it.id } shouldContainExactly listOf(second.id!!)
                    firstPage.hasNext shouldBe true
                    secondPage.contents
                        .map { it.id } shouldContainExactly listOf(first.id!!)
                    secondPage.hasNext shouldBe false
                }
            }

            When("반복 설정이 있는 할 일 목록 조회를") {
                val repeatUntil =
                    RandomFixture
                        .futureDateTime(30, TimeUnit.DAYS)
                        .toInstant()
                        .toKotlinInstant()
                val action =
                    insertAction(
                        linkId = link.id!!,
                        ownerId = user.id!!,
                        title = "repeat action",
                        repeatUntil = repeatUntil,
                        repeatDays = listOf(RepeatDay.TUE, RepeatDay.THU),
                        repeatTime = LocalTime.of(8, 45),
                        repeatTimezone =
                            java.time.ZoneId
                                .of("Asia/Seoul"),
                    )
                val actual =
                    getActionsService.getMemberActions(
                        loginId = user.id!!,
                        order = "latest",
                        scrollRequest = ScrollRequest(size = 50),
                        isCompleted = null,
                        reminderAt = null,
                    )

                Then("반복 종료일, 요일, 시간을 반환한다") {
                    val content =
                        actual.contents
                            .first { it.id == action.id!! }

                    content.repeatUntil
                        .truncatedToSecond() shouldBe repeatUntil.truncatedToSecond()
                    content.repeatDays shouldBe listOf(RepeatDay.TUE, RepeatDay.THU)
                    content.repeatTime shouldBe "08:45"
                }
            }

            When("완료 여부 필터를 적용하면") {
                val completedAt =
                    RandomFixture
                        .randomDateTime()
                        .toInstant()
                        .toKotlinInstant()
                val completed =
                    insertAction(linkId = link.id!!, ownerId = user.id!!, title = "done", completedAt = completedAt)
                val incomplete = insertAction(linkId = link.id!!, ownerId = user.id!!, title = "action")
                val completedResult =
                    getActionsService.getMemberActions(
                        loginId = user.id!!,
                        order = "latest",
                        scrollRequest = ScrollRequest(size = 50),
                        isCompleted = true,
                        reminderAt = null,
                    )
                val incompleteResult =
                    getActionsService.getMemberActions(
                        loginId = user.id!!,
                        order = "latest",
                        scrollRequest = ScrollRequest(size = 50),
                        isCompleted = false,
                        reminderAt = null,
                    )

                Then("조건에 맞는 할 일만 반환한다") {
                    completedResult.contents
                        .map { it.id } shouldContainExactly listOf(completed.id!!)
                    completedResult.contents
                        .first()
                        .completedAt
                        .truncatedToSecond() shouldBe completedAt.truncatedToSecond()
                    incompleteResult.contents
                        .map { it.id } shouldContainExactly listOf(incomplete.id!!)
                    incompleteResult.contents
                        .first()
                        .completedAt shouldBe null
                }
            }

            When("알림 예정 필터를 적용하면") {
                val upcomingAt =
                    RandomFixture
                        .futureDateTime(3, TimeUnit.DAYS)
                        .toInstant()
                        .toKotlinInstant()
                val overdueAt =
                    RandomFixture
                        .pastDateTime(3, TimeUnit.DAYS)
                        .toInstant()
                        .toKotlinInstant()
                val upcoming =
                    insertAction(linkId = link.id!!, ownerId = user.id!!, title = "upcoming", reminderAt = upcomingAt)
                insertAction(linkId = link.id!!, ownerId = user.id!!, title = "overdue", reminderAt = overdueAt)
                val actual =
                    getActionsService.getMemberActions(
                        loginId = user.id!!,
                        order = "latest",
                        scrollRequest = ScrollRequest(size = 50),
                        isCompleted = null,
                        reminderAt = "upcoming",
                    )

                Then("미완료이면서 현재 이후 알림인 할 일만 반환한다") {
                    actual.contents
                        .map { it.id } shouldContainExactly listOf(upcoming.id!!)
                }
            }

            When("기한 지남 필터를 적용하면") {
                val upcomingAt =
                    RandomFixture
                        .futureDateTime(3, TimeUnit.DAYS)
                        .toInstant()
                        .toKotlinInstant()
                val overdueAt =
                    RandomFixture
                        .pastDateTime(3, TimeUnit.DAYS)
                        .toInstant()
                        .toKotlinInstant()
                insertAction(linkId = link.id!!, ownerId = user.id!!, title = "upcoming", reminderAt = upcomingAt)
                val overdue =
                    insertAction(linkId = link.id!!, ownerId = user.id!!, title = "overdue", reminderAt = overdueAt)
                val completedOverdue =
                    insertAction(
                        linkId = link.id!!,
                        ownerId = user.id!!,
                        title = "completed overdue",
                        reminderAt = overdueAt,
                        completedAt = overdueAt,
                    )
                val actual =
                    getActionsService.getMemberActions(
                        loginId = user.id!!,
                        order = "latest",
                        scrollRequest = ScrollRequest(size = 50),
                        isCompleted = null,
                        reminderAt = "overdue",
                    )

                Then("미완료이면서 현재 이전 알림인 할 일만 반환한다") {
                    actual.contents
                        .map { it.id } shouldContainExactly listOf(overdue.id!!)
                    actual.contents
                        .map { it.id }
                        .contains(completedOverdue.id!!) shouldBe false
                }
            }

            When("페이지 크기가 0 이하이면") {
                repeat(51) {
                    insertAction(linkId = link.id!!, ownerId = user.id!!, title = "action $it")
                }
                val actual =
                    getActionsService.getMemberActions(
                        loginId = user.id!!,
                        order = "latest",
                        scrollRequest = ScrollRequest(size = 0),
                        isCompleted = null,
                        reminderAt = null,
                    )

                Then("기본 크기 50을 사용한다") {
                    actual.contents shouldHaveSize 50
                    actual.hasNext shouldBe true
                }
            }

            When("커서가 올바르지 않으면") {
                val get =
                    suspend {
                        getActionsService.getMemberActions(
                            loginId = user.id!!,
                            order = "latest",
                            scrollRequest = ScrollRequest(cursor = "not-base64", size = 50),
                            isCompleted = null,
                            reminderAt = null,
                        )
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_CURSOR_MALFORMED.message) {
                        get()
                    }
                }
            }

            When("알림 필터가 올바르지 않으면") {
                val get =
                    suspend {
                        getActionsService.getMemberActions(
                            loginId = user.id!!,
                            order = "latest",
                            scrollRequest = ScrollRequest(size = 50),
                            isCompleted = null,
                            reminderAt = "soon",
                        )
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_FILTER.message) {
                        get()
                    }
                }
            }

            When("로그인 사용자가 없으면") {
                val get =
                    suspend {
                        getActionsService.getMemberActions(
                            loginId = RandomFixture.randomId(),
                            order = "latest",
                            scrollRequest = ScrollRequest(size = 50),
                            isCompleted = null,
                            reminderAt = null,
                        )
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_OWNER_NOT_FOUND.message) {
                        get()
                    }
                }
            }
        }

        Given("로그인 사용자의 알림 없음·지난 알림·앞으로의 알림·완료·반복 액션") {
            When("정렬 없이 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId)
                val legacy = getActions(ownerId = actions.ownerId, order = "latest")

                Then("만든 날 값과 무관하게 id 내림차순이고 기존 latest와 같은 순서다") {
                    actual.ids() shouldContainExactly actions.idDesc
                    actual.ids() shouldNotBe actions.createdAtDesc
                    legacy.ids() shouldContainExactly actions.idDesc
                }
            }

            When("만든 날 오름차순으로 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId, orderKey = "created_at", order = "asc")

                Then("만든 날 값과 무관하게 id 오름차순이다") {
                    actual.ids() shouldContainExactly
                        actions.idDesc
                            .reversed()
                }
            }

            When("알림일 오름차순으로 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId, orderKey = "reminder_at")

                Then("알림 임박 순이고 알림 없는 액션은 맨 뒤다") {
                    actual.ids() shouldContainExactly
                        listOf(
                            actions.completedEarlier,
                            actions.overdue,
                            actions.repeatOverdue,
                            actions.upcoming,
                            actions.upcomingLater,
                        ) +
                        actions.withoutReminder
                            .sorted()
                }
            }

            When("알림일 내림차순으로 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId, orderKey = "reminder_at", order = "desc")

                Then("알림 늦은 순이고 알림 없는 액션은 여전히 맨 뒤다") {
                    actual.ids() shouldContainExactly
                        listOf(
                            actions.upcomingLater,
                            actions.upcoming,
                            actions.repeatOverdue,
                            actions.overdue,
                            actions.completedEarlier,
                        ) +
                        actions.withoutReminder
                            .sortedDescending()
                }
            }

            When("완료일 내림차순·오름차순으로 조회하면") {
                val actions = insertMixedActions()
                val desc = getActions(ownerId = actions.ownerId, orderKey = "completed_at")
                val asc = getActions(ownerId = actions.ownerId, orderKey = "completed_at", order = "asc")

                Then("완료일 순이고 미완료 액션은 두 방향 모두 맨 뒤다") {
                    desc.ids() shouldContainExactly
                        listOf(actions.completedLater, actions.completedEarlier) +
                        actions.incomplete
                            .sortedDescending()
                    asc.ids() shouldContainExactly
                        listOf(actions.completedEarlier, actions.completedLater) +
                        actions.incomplete
                            .sorted()
                }
            }

            When("필터 없이 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId)

                Then("각 액션의 status가 상태 규칙대로이고 createdAt이 저장된 값이다") {
                    actual.contents
                        .associate { it.id to it.status } shouldBe actions.statusById
                    actual.contents.forEach { content ->
                        content.createdAt shouldBe
                            actionRepository
                                .findById(content.id)!!
                                .createdAt
                    }
                }
            }

            When("status=active로 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId, status = "active")

                Then("미완료이면서 알림 시각이 지나지 않은 액션(알림 없음 포함)만 나온다") {
                    actual.ids() shouldContainExactlyInAnyOrder actions.active
                    actual.contents
                        .map { it.status }
                        .toSet() shouldBe setOf(ActionStatus.ACTIVE)
                }
            }

            When("status=overdue로 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId, status = "overdue")

                Then("미완료이면서 알림 시각이 지난 액션만 나온다") {
                    actual.ids() shouldContainExactlyInAnyOrder actions.overdueIds
                    actual.contents
                        .map { it.status }
                        .toSet() shouldBe setOf(ActionStatus.OVERDUE)
                }
            }

            When("status=completed로 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId, status = "completed")

                Then("완료된 액션만 나온다") {
                    actual.ids() shouldContainExactlyInAnyOrder actions.completed
                    actual.contents
                        .map { it.status }
                        .toSet() shouldBe setOf(ActionStatus.COMPLETED)
                }
            }

            When("status를 대문자로 보내면") {
                val actions = insertMixedActions()
                val upper = getActions(ownerId = actions.ownerId, status = "OVERDUE")
                val lower = getActions(ownerId = actions.ownerId, status = "overdue")

                Then("소문자로 보낸 것과 같은 결과다") {
                    upper.ids() shouldContainExactly lower.ids()
                }
            }

            When("status=completed와 완료일 내림차순으로 조회하면") {
                val actions = insertMixedActions()
                val actual =
                    getActions(
                        ownerId = actions.ownerId,
                        status = "completed",
                        orderKey = "completed_at",
                        order = "desc",
                    )

                Then("완료된 액션만 최근 완료 순으로 나온다") {
                    actual.ids() shouldContainExactly listOf(actions.completedLater, actions.completedEarlier)
                }
            }

            When("기존 isCompleted·reminderAt 필터로 조회하면") {
                val actions = insertMixedActions()
                val completed = getActions(ownerId = actions.ownerId, isCompleted = true)
                val overdue = getActions(ownerId = actions.ownerId, reminderAt = "overdue")

                Then("지금과 같은 결과다") {
                    completed.ids() shouldContainExactlyInAnyOrder actions.completed
                    overdue.ids() shouldContainExactlyInAnyOrder actions.overdueIds
                }
            }

            When("status와 isCompleted를 함께 보내면") {
                val actions = insertMixedActions()
                val get = suspend { getActions(ownerId = actions.ownerId, status = "active", isCompleted = false) }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_FILTER.message) {
                        get()
                    }
                }
            }

            When("status와 reminderAt을 함께 보내면") {
                val actions = insertMixedActions()
                val get = suspend { getActions(ownerId = actions.ownerId, status = "overdue", reminderAt = "overdue") }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_FILTER.message) {
                        get()
                    }
                }
            }

            When("모르는 status 값이면") {
                val actions = insertMixedActions()
                val get = suspend { getActions(ownerId = actions.ownerId, status = "upcoming") }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_FILTER.message) {
                        get()
                    }
                }
            }
        }

        Given("다음 회차 시각이 지났지만 아직 발송 전인 미완료 반복 액션과 반복이 끝나 알림 시각이 없는 반복 액션") {
            When("status=overdue로 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId, status = "overdue")

                Then("회차 시각이 지난 반복 액션만 OVERDUE로 나온다") {
                    actual.ids() shouldContain actions.repeatOverdue
                    actual.ids() shouldNotContain actions.repeatEnded
                    actual.contents
                        .first { it.id == actions.repeatOverdue }
                        .status shouldBe ActionStatus.OVERDUE
                }
            }

            When("status=active로 조회하면") {
                val actions = insertMixedActions()
                val actual = getActions(ownerId = actions.ownerId, status = "active")

                Then("반복이 끝난 액션이 ACTIVE로 나온다") {
                    actual.ids() shouldContain actions.repeatEnded
                    actual.ids() shouldNotContain actions.repeatOverdue
                    actual.contents
                        .first { it.id == actions.repeatEnded }
                        .status shouldBe ActionStatus.ACTIVE
                }
            }
        }

        Given("같은 알림 시각의 액션들과 만든 날 값이 id와 반대 순서인 액션들") {
            When("알림일 오름차순·내림차순으로 조회하면") {
                val owner = insertOwner()
                val reminderAt =
                    Clock.System
                        .now() + 3.hours
                val ids = List(3) { insertActionOf(owner = owner, reminderAt = reminderAt) }
                val asc = getActions(ownerId = owner.userId, orderKey = "reminder_at", order = "asc")
                val desc = getActions(ownerId = owner.userId, orderKey = "reminder_at", order = "desc")
                val ascPages = allPages(ownerId = owner.userId, orderKey = "reminder_at", order = "asc", size = 1)

                Then("같은 알림 시각끼리는 id가 각각 오름차순·내림차순이다") {
                    asc.ids() shouldContainExactly ids.sorted()
                    desc.ids() shouldContainExactly ids.sortedDescending()
                    ascPages.flatten() shouldContainExactly ids.sorted()
                }
            }

            When("만든 날 오름차순·내림차순으로 조회하면") {
                val owner = insertOwner()
                val base = RandomFixture.randomPastInstant()
                val ids = List(3) { index -> insertActionOf(owner = owner, createdAt = base - index.hours) }
                val asc = getActions(ownerId = owner.userId, orderKey = "created_at", order = "asc")
                val desc = getActions(ownerId = owner.userId, orderKey = "created_at", order = "desc")
                val descPages = allPages(ownerId = owner.userId, orderKey = "created_at", order = "desc", size = 1)

                Then("만든 날 값과 무관하게 id가 각각 오름차순·내림차순이다") {
                    asc.ids() shouldContainExactly ids.sorted()
                    desc.ids() shouldContainExactly ids.sortedDescending()
                    descPages.flatten() shouldContainExactly ids.sortedDescending()
                }
            }
        }

        Given("한 페이지보다 많은 액션(알림 있는 것과 없는 것이 섞임)") {
            When("알림일 오름차순으로 다음 커서를 따라 끝까지 조회하면") {
                val actions = insertMixedActions()
                val expected = getActions(ownerId = actions.ownerId, orderKey = "reminder_at").ids()
                val pages =
                    listOf(1, 2, 3).map { size ->
                        allPages(ownerId = actions.ownerId, orderKey = "reminder_at", size = size)
                    }

                Then("알림 있는 구간에서 알림 없는 구간으로 넘어가는 경계를 포함해 겹치거나 빠지는 액션이 없다") {
                    pages.forEach { it.flatten() shouldContainExactly expected }
                }
            }

            When("알림일 내림차순으로 페이지 경계가 알림 없는 구간 안에 오도록 조회하면") {
                val actions = insertMixedActions()
                val expected = getActions(ownerId = actions.ownerId, orderKey = "reminder_at", order = "desc").ids()
                val pages = allPages(ownerId = actions.ownerId, orderKey = "reminder_at", order = "desc", size = 6)
                val pagesBySize =
                    listOf(1, 2, 3, 5).map { size ->
                        allPages(ownerId = actions.ownerId, orderKey = "reminder_at", order = "desc", size = size)
                    }

                Then("다음 페이지가 알림 없는 구간에서 겹치거나 빠지지 않고 이어진다") {
                    pages
                        .first()
                        .last() shouldBe
                        actions.withoutReminder
                            .max()
                    pages.flatten() shouldContainExactly expected
                    pagesBySize.forEach { it.flatten() shouldContainExactly expected }
                }
            }

            When("완료일 내림차순으로 다음 커서를 따라 끝까지 조회하면") {
                val actions = insertMixedActions()
                val expected = getActions(ownerId = actions.ownerId, orderKey = "completed_at").ids()
                val pages =
                    listOf(1, 2, 3).map { size ->
                        allPages(ownerId = actions.ownerId, orderKey = "completed_at", size = size)
                    }

                Then("완료·미완료 경계를 포함해 겹치거나 빠지는 액션이 없다") {
                    pages.forEach { it.flatten() shouldContainExactly expected }
                }
            }

            When("기존 형식 id만 든 LATEST 커서로 정렬 없이 조회하면") {
                val actions = insertMixedActions()
                val cursorId = actions.idDesc[2]
                val legacyCursor =
                    SearchCursorCodec.encode(
                        order = SearchOrder.LATEST,
                        value = ActionSearchCursorValue(id = cursorId),
                    )
                val actual = getActions(ownerId = actions.ownerId, cursor = legacyCursor)

                Then("커서 액션 다음부터 id 내림차순으로 이어진다") {
                    actual.ids() shouldContainExactly
                        actions.idDesc
                            .drop(3)
                }
            }

            When("만든 날 값이 든 만든 날 내림차순 커서로 조회하면") {
                val actions = insertMixedActions()
                val cursorId = actions.idDesc[2]
                val cursor =
                    Base64CursorCodec.encode(
                        SortCursor(
                            orderKey = ActionOrderKey.CREATED_AT,
                            direction = SortDirection.DESC,
                            value =
                                buildJsonObject {
                                    put("id", cursorId)
                                    put(
                                        "createdAt",
                                        RandomFixture
                                            .randomPastInstant()
                                            .toString(),
                                    )
                                },
                        ),
                    )
                val actual = getActions(ownerId = actions.ownerId, cursor = cursor)

                Then("만든 날 값은 무시하고 커서 액션 다음부터 id 내림차순으로 이어진다") {
                    actual.ids() shouldContainExactly
                        actions.idDesc
                            .drop(3)
                }
            }

            When("기존 형식 id 커서의 액션이 삭제되었으면") {
                val actions = insertMixedActions()
                val deletedId = actions.idDesc[2]
                actionRepository.deleteById(deletedId)
                val legacyCursor =
                    SearchCursorCodec.encode(
                        order = SearchOrder.LATEST,
                        value = ActionSearchCursorValue(id = deletedId),
                    )
                val actual = getActions(ownerId = actions.ownerId, cursor = legacyCursor)

                Then("예외 없이 지운 액션 다음부터 id 내림차순으로 이어진다") {
                    actual.ids() shouldContainExactly
                        actions.idDesc
                            .drop(3)
                }
            }

            When("커서에 id가 없으면") {
                val actions = insertMixedActions()
                val cursor =
                    Base64CursorCodec.encode(
                        ActionSearchCursor(
                            orderKey = ActionOrderKey.REMINDER_AT,
                            direction = SortDirection.ASC,
                            value =
                                ActionSearchCursorValue(
                                    reminderAt =
                                        Clock.System
                                            .now(),
                                ),
                        ),
                    )
                val get = suspend { getActions(ownerId = actions.ownerId, orderKey = "reminder_at", cursor = cursor) }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_CURSOR_FIELD_MISSING.message) {
                        get()
                    }
                }
            }
        }

        Given("목록을 읽은 뒤 상태를 정하기 전에 다른 기기에서 지운 액션") {
            When("조회하면") {
                val actions = insertMixedActions()
                val deletedId =
                    actions.idDesc
                        .first()
                val racingService =
                    GetActionsService(
                        tx = koinGet(),
                        actionRepository =
                            object : ActionRepository by actionRepository {
                                override suspend fun findAllByIds(actionIds: List<Long>): List<Action> {
                                    actionRepository.deleteById(deletedId)
                                    return actionRepository.findAllByIds(actionIds)
                                }
                            },
                        userRepository = userRepository,
                    )
                val actual =
                    racingService.getMemberActions(
                        loginId = actions.ownerId,
                        scrollRequest = ScrollRequest(size = 50),
                        isCompleted = null,
                        reminderAt = null,
                    )

                Then("지운 액션만 빠지고 나머지는 그대로 나온다") {
                    actual.ids() shouldContainExactly
                        actions.idDesc
                            .drop(1)
                }
            }
        }

        Given("상태 필터에 맞는 액션이 없을 때") {
            When("status=overdue로 조회하면") {
                val owner = insertOwner()
                insertActionOf(
                    owner = owner,
                    reminderAt =
                        Clock.System
                            .now() + 3.hours,
                )
                insertActionOf(owner = owner, reminderAt = null)
                val actual = getActions(ownerId = owner.userId, status = "overdue")

                Then("빈 목록이고 다음 커서가 없다") {
                    actual.isEmpty shouldBe true
                    actual.contents
                        .shouldBeEmpty()
                    actual.hasNext shouldBe false
                    actual.nextCursor shouldBe null
                }
            }
        }

        Given("다른 사용자의 액션이 함께 있을 때") {
            When("어떤 상태·기준·방향으로 조회해도") {
                val mine = insertMixedActions()
                val others = insertMixedActions()
                val requests =
                    listOf(null, "active", "overdue", "completed").flatMap { status ->
                        listOf("reminder_at", "created_at", "completed_at").flatMap { orderKey ->
                            listOf("asc", "desc").map { order -> Triple(status, orderKey, order) }
                        }
                    }
                val seen =
                    requests.flatMap { (status, orderKey, order) ->
                        getActions(ownerId = mine.ownerId, status = status, orderKey = orderKey, order = order).ids()
                    }

                Then("다른 사용자의 액션은 나오지 않는다") {
                    seen.toSet() shouldBe mine.statusById.keys
                    seen.none { it in others.statusById.keys } shouldBe true
                }
            }
        }
    })

private fun ScrollResponse<GetActionsContentResponse>.ids(): List<Long> = contents.map { it.id }

private fun updateCreatedAt(
    actionId: Long,
    createdAt: Instant,
) {
    Actions.update({ Actions.id eq actionId }) { it[Actions.createdAt] = createdAt.toJavaInstant() }
}

private class ActionOwner(
    val userId: Long,
    val linkId: Long,
)

private class MixedActions(
    val ownerId: Long,
    val noReminder: Long,
    val overdue: Long,
    val upcoming: Long,
    val upcomingLater: Long,
    val completedEarlier: Long,
    val completedLater: Long,
    val repeatOverdue: Long,
    val repeatEnded: Long,
) {
    val createdAtDesc: List<Long> =
        listOf(
            repeatEnded,
            upcoming,
            completedEarlier,
            repeatOverdue,
            noReminder,
            completedLater,
            upcomingLater,
            overdue,
        )
    val idDesc: List<Long> =
        listOf(
            noReminder,
            overdue,
            upcoming,
            upcomingLater,
            completedEarlier,
            completedLater,
            repeatOverdue,
            repeatEnded,
        ).sortedDescending()
    val withoutReminder: List<Long> = listOf(noReminder, completedLater, repeatEnded)
    val incomplete: List<Long> = listOf(noReminder, overdue, upcoming, upcomingLater, repeatOverdue, repeatEnded)
    val active: List<Long> = listOf(noReminder, upcoming, upcomingLater, repeatEnded)
    val overdueIds: List<Long> = listOf(overdue, repeatOverdue)
    val completed: List<Long> = listOf(completedEarlier, completedLater)
    val statusById: Map<Long, ActionStatus> =
        active.associateWith { ActionStatus.ACTIVE } +
            overdueIds.associateWith { ActionStatus.OVERDUE } +
            completed.associateWith { ActionStatus.COMPLETED }
}
