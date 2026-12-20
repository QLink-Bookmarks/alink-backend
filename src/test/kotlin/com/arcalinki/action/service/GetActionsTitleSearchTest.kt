package com.arcalinki.action.service

import com.arcalinki.action.domain.ActionStatus
import com.arcalinki.action.dto.GetActionsContentResponse
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.common.scroll.ScrollResponse
import com.arcalinki.link.domain.Link
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class GetActionsTitleSearchTest :
    BaseServiceTest({
        val service = koinGet<GetActionsService>()
        val users = koinGet<UserRepository>()
        val links = koinGet<LinkRepository>()
        val actions = koinGet<ActionRepository>()

        suspend fun insertLink(title: String = RandomFixture.randomSentenceWithMax(300)): Link {
            val user = users.insert(UserFixture.createRandomValidUser())
            return links.insert(LinkFixture.createRandomLinkOf(ownerId = user.id!!, title = title))
        }

        suspend fun insertAction(
            link: Link,
            title: String,
            reminderAt: Instant? = null,
            completedAt: Instant? = null,
        ): Long =
            actions
                .insert(
                    ActionFixture.createRandomActionOf(
                        linkId = link.id!!,
                        ownerId = link.ownerId,
                        title = title,
                        reminderAt = reminderAt,
                        completedAt = completedAt,
                    ),
                ).id!!

        suspend fun search(
            ownerId: Long,
            query: String?,
            status: String? = null,
            isCompleted: Boolean? = null,
            reminderAt: String? = null,
            orderKey: String? = null,
            order: String? = null,
            size: Int = 50,
            cursor: String? = null,
        ) = service.getActions(
            loginId = ownerId,
            query = query,
            status = status,
            isCompleted = isCompleted,
            reminderAt = reminderAt,
            orderKey = orderKey,
            order = order,
            scrollRequest = ScrollRequest(cursor = cursor, size = size),
        )

        Given("제목과 연결된 링크 제목, 상태, 소유자가 다른 액션을 저장한 사용자") {
            val keyword = "Plan-${RandomFixture.randomUuid().take(8)}"
            val linkOnlyKeyword = RandomFixture.randomUuid()
            val unrelatedTitle = RandomFixture.randomUuid()
            lateinit var link: Link
            var activeId = 0L
            var overdueId = 0L
            var completedId = 0L
            var unrelatedActiveId = 0L
            val past = RandomFixture.randomPastInstant()
            val future = RandomFixture.randomFutureInstantAfterTomorrow()

            beforeTest {
                link = insertLink(title = linkOnlyKeyword)
                activeId = insertAction(link = link, title = "오늘 $keyword 확인", reminderAt = future)
                overdueId = insertAction(link = link, title = "이번 주 $keyword 확인", reminderAt = past)
                completedId = insertAction(link = link, title = "$keyword 확인 완료", reminderAt = past, completedAt = past)
                unrelatedActiveId = insertAction(link = link, title = unrelatedTitle, reminderAt = future)
                insertAction(link = link, title = unrelatedTitle, reminderAt = past)
                insertAction(link = link, title = unrelatedTitle, completedAt = past)
                insertAction(link = insertLink(), title = "오늘 $keyword 확인", reminderAt = future)
            }

            When("제목의 연속한 일부로 검색하면") {
                Then("제목과 일치하는 본인 액션을 조회한다") {
                    val expected = actions.findAllByIds(listOf(activeId, overdueId, completedId))
                    search(ownerId = link.ownerId, query = keyword).ids() shouldContainExactlyInAnyOrder
                        expected.map { it.id }
                }
            }

            When("연결된 링크 제목에만 있는 단어로 검색하면") {
                Then("저장된 액션이 결과에 나오지 않는다") {
                    actions
                        .findAllByLinkId(link.id!!)
                        .isNotEmpty() shouldBe true
                    search(ownerId = link.ownerId, query = linkOnlyKeyword)
                        .contents
                        .shouldBeEmpty()
                }
            }

            When("양끝에 공백을 붙이고 대소문자를 바꿔 검색하면") {
                Then("같은 제목 일치 행을 조회한다") {
                    val expected = actions.findAllByIds(listOf(activeId, overdueId, completedId))
                    search(ownerId = link.ownerId, query = " \t${keyword.uppercase()} \n")
                        .ids() shouldContainExactlyInAnyOrder expected.map { it.id }
                }
            }

            When("공백만 담긴 검색어를 진행 중 필터와 함께 보내면") {
                Then("제목에 관계없이 진행 중인 본인 액션을 조회한다") {
                    val expected = actions.findAllByIds(listOf(activeId, unrelatedActiveId))
                    search(ownerId = link.ownerId, query = " \t ", status = "active")
                        .ids() shouldContainExactlyInAnyOrder expected.map { it.id }
                }
            }

            When("제목 검색어를 각 상태 필터와 함께 보내면") {
                Then("제목과 선택한 상태에 모두 일치하는 행을 조회한다") {
                    val filters =
                        mapOf(
                            ActionStatus.ACTIVE to activeId,
                            ActionStatus.OVERDUE to overdueId,
                            ActionStatus.COMPLETED to completedId,
                        )
                    for ((status, id) in filters) {
                        val expected =
                            actions
                                .findById(id)
                                .shouldNotBeNull()
                        val response = search(ownerId = link.ownerId, query = keyword, status = status.name)
                        response.ids() shouldContainExactly listOf(expected.id)
                        response.contents
                            .single()
                            .status shouldBe status
                    }
                }
            }

            When("제목 검색어를 기존 완료 여부 필터와 함께 보내면") {
                Then("제목과 완료 여부에 모두 일치하는 본인 액션을 조회한다") {
                    val completed =
                        actions
                            .findById(completedId)
                            .shouldNotBeNull()
                    val incomplete = actions.findAllByIds(listOf(activeId, overdueId))
                    search(ownerId = link.ownerId, query = keyword, isCompleted = true).ids() shouldContainExactly
                        listOf(completed.id)
                    search(ownerId = link.ownerId, query = keyword, isCompleted = false)
                        .ids() shouldContainExactlyInAnyOrder incomplete.map { it.id }
                }
            }

            When("제목 검색어를 기존 알림 시점 필터와 함께 보내면") {
                Then("제목과 미완료 알림 시점에 모두 일치하는 본인 액션을 조회한다") {
                    val overdue =
                        actions
                            .findById(overdueId)
                            .shouldNotBeNull()
                    val upcoming =
                        actions
                            .findById(activeId)
                            .shouldNotBeNull()
                    search(ownerId = link.ownerId, query = keyword, reminderAt = "overdue").ids() shouldContainExactly
                        listOf(overdue.id)
                    search(ownerId = link.ownerId, query = keyword, reminderAt = "upcoming").ids() shouldContainExactly
                        listOf(upcoming.id)
                }
            }

            When("타인에게도 같은 제목이 있는 검색어를 보내면") {
                Then("본인 소유 일치 행만 조회한다") {
                    val expected =
                        actions
                            .findById(activeId)
                            .shouldNotBeNull()
                    search(ownerId = link.ownerId, query = expected.title).ids() shouldContainExactly
                        listOf(expected.id)
                }
            }

            When("존재하지 않는 제목을 검색하면") {
                Then("빈 목록이고 다음 커서가 없다") {
                    val page = search(ownerId = link.ownerId, query = RandomFixture.randomUuid())
                    page.isEmpty shouldBe true
                    page.contents
                        .shouldBeEmpty()
                    page.hasNext shouldBe false
                    page.nextCursor shouldBe null
                }
            }

            When("제목 검색어를 잘못된 상태 값과 함께 보내면") {
                val get =
                    suspend { search(ownerId = link.ownerId, query = keyword, status = RandomFixture.randomUuid()) }

                Then("필터 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_FILTER.message) { get() }
                }
            }
        }

        Given("제목에 서로 다른 특수 문자를 포함한 액션을 저장한 사용자") {
            val prefix = RandomFixture.randomUuid()
            lateinit var link: Link
            var percentId = 0L
            var underscoreId = 0L
            var backslashId = 0L

            beforeTest {
                link = insertLink()
                percentId = insertAction(link = link, title = "$prefix%")
                underscoreId = insertAction(link = link, title = "${prefix}_")
                backslashId = insertAction(link = link, title = "$prefix\\")
            }

            When("제목에 들어 있는 특수 문자를 검색하면") {
                Then("해당 문자를 실제 제목에 포함한 행만 조회한다") {
                    for ((character, id) in mapOf("%" to percentId, "_" to underscoreId, "\\" to backslashId)) {
                        val expected =
                            actions
                                .findById(id)
                                .shouldNotBeNull()
                        search(ownerId = link.ownerId, query = character).ids() shouldContainExactly listOf(expected.id)
                    }
                }
            }
        }

        Given("같은 알림 시각에 제목 일치 행과 비일치 행을 섞어 저장한 사용자") {
            val keyword =
                RandomFixture
                    .randomUuid()
                    .take(8)
            val reminder =
                Clock.System
                    .now() + 3.days
            lateinit var link: Link
            lateinit var matchingIds: List<Long>

            beforeTest {
                link = insertLink()
                val first =
                    insertAction(
                        link = link,
                        title = "$keyword ${RandomFixture.randomUuid().take(8)}",
                        reminderAt = reminder,
                    )
                insertAction(link = link, title = RandomFixture.randomUuid(), reminderAt = reminder)
                val second = insertAction(link = link, title = keyword, reminderAt = reminder)
                val third = insertAction(link = link, title = keyword, reminderAt = reminder)
                insertAction(link = link, title = RandomFixture.randomUuid(), reminderAt = reminder)
                insertAction(link = link, title = keyword, completedAt = RandomFixture.randomPastInstant())
                matchingIds = listOf(first, second, third)
            }

            When("기본 목록의 첫 페이지 밖에 있는 단 하나의 일치 제목을 검색하면") {
                Then("일치 행을 검색 결과의 첫 페이지에서 조회한다") {
                    val expected =
                        actions
                            .findById(matchingIds.first())
                            .shouldNotBeNull()
                    search(ownerId = link.ownerId, query = null, size = 1)
                        .ids()
                        .contains(expected.id) shouldBe false
                    search(ownerId = link.ownerId, query = expected.title, size = 1).ids() shouldContainExactly
                        listOf(expected.id)
                }
            }

            When("제목과 상태 일치 행 수가 페이지 크기와 같으면") {
                Then("모든 일치 행이 첫 페이지에 나오고 다음 커서가 없다") {
                    val expected =
                        actions
                            .findAllByIds(matchingIds)
                            .map { it.id!! }
                            .sortedDescending()
                    val page = search(ownerId = link.ownerId, query = keyword, status = "active", size = expected.size)
                    page.ids() shouldContainExactly expected
                    page.hasNext shouldBe false
                    page.nextCursor shouldBe null
                }
            }

            suspend fun page(
                order: String,
                cursor: String? = null,
            ) = search(
                ownerId = link.ownerId,
                query = keyword,
                status = "active",
                orderKey = "reminder_at",
                order = order,
                size = 1,
                cursor = cursor,
            )

            When("일치 행이 페이지 크기를 넘겨 같은 조건으로 커서를 이어 보내면") {
                Then("빠짐과 중복 없이 정렬과 같은 방향의 ID 순서로 이어진다") {
                    val ascending =
                        actions
                            .findAllByIds(matchingIds)
                            .map { it.id!! }
                            .sorted()
                    for ((order, expected) in mapOf("asc" to ascending, "desc" to ascending.reversed())) {
                        val first = page(order = order)
                        val second =
                            page(
                                order = order,
                                cursor =
                                    first.nextCursor
                                        .shouldNotBeNull(),
                            )
                        val third =
                            page(
                                order = order,
                                cursor =
                                    second.nextCursor
                                        .shouldNotBeNull(),
                            )
                        (first.ids() + second.ids() + third.ids()) shouldContainExactly expected
                        first.hasNext shouldBe true
                        second.hasNext shouldBe true
                        third.hasNext shouldBe false
                        third.nextCursor shouldBe null
                    }
                }
            }

            When("같은 제목과 상태, 정렬, 커서로 다시 조회하면") {
                Then("같은 페이지 행과 다음 페이지 여부를 얻는다") {
                    val expected =
                        actions
                            .findAllByIds(matchingIds)
                            .map { it.id!! }
                            .sorted()[1]
                    val cursor =
                        page(order = "asc")
                            .nextCursor
                            .shouldNotBeNull()
                    val second = page(order = "asc", cursor = cursor)
                    second.ids() shouldContainExactly listOf(expected)
                    second.hasNext shouldBe true
                    page(order = "asc", cursor = cursor) shouldBe second
                }
            }
        }

        Given("저장소에 존재하지 않는 로그인 사용자") {
            When("제목을 검색하면") {
                val get = suspend { search(ownerId = RandomFixture.randomId(), query = RandomFixture.randomUuid()) }

                Then("사용자 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_OWNER_NOT_FOUND.message) { get() }
                }
            }
        }
    })

private fun ScrollResponse<GetActionsContentResponse>.ids(): List<Long> = contents.map { it.id }
