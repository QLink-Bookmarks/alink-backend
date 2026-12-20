package com.arcalinki.user.service

import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.dto.ReadableLinkCountsQuery
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.repository.LinkViewRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.LinkViewFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.support.truncatedToSecond
import com.arcalinki.user.dto.GetMyHomeResponse
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class GetMyHomeServiceTest :
    BaseServiceTest({
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val linkViewRepository = koinGet<LinkViewRepository>()
        val actionRepository = koinGet<ActionRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val folderMemberRepository = koinGet<FolderMemberRepository>()
        val service = koinGet<GetMyHomeService>()
        val now =
            Clock.System
                .now()
                .truncatedToSecond()!!

        suspend fun insertLink(
            ownerId: Long,
            createdAt: Instant,
            folderId: Long? = null,
            favoriteAt: Instant? = null,
            status: LinkStatus = LinkStatus.C,
        ): Link =
            linkRepository.insert(
                LinkFixture.createRandomLinkOf(
                    ownerId = ownerId,
                    folderId = folderId,
                    createdAt = createdAt,
                    favoriteAt = favoriteAt,
                    status = status,
                ),
            )

        suspend fun insertAction(
            link: Link,
            reminderAt: Instant?,
            completedAt: Instant? = null,
        ) = actionRepository.insert(
            ActionFixture.createRandomActionOf(
                linkId = link.id!!,
                ownerId = link.ownerId,
                reminderAt = reminderAt,
                completedAt = completedAt,
            ),
        )

        Given("자기 링크와 공유 폴더 링크, 즐겨찾기, 액션이 있는 사용자") {
            lateinit var fixedNow: Instant
            var userId = 0L
            var otherId = 0L
            lateinit var ownLink: Link

            val fixedTimeLinkRepository =
                object : LinkRepository by linkRepository {
                    override suspend fun countReadable(
                        userId: Long,
                        recentSince: Instant,
                        frequentViewSince: Instant,
                        minFrequentViewCount: Long,
                        forgottenSavedAtOrBefore: Instant,
                        forgottenViewedAtOrBefore: Instant,
                    ): ReadableLinkCountsQuery =
                        linkRepository.countReadable(
                            userId = userId,
                            recentSince = fixedNow - 96.hours,
                            frequentViewSince = frequentViewSince,
                            minFrequentViewCount = minFrequentViewCount,
                            forgottenSavedAtOrBefore = forgottenSavedAtOrBefore,
                            forgottenViewedAtOrBefore = forgottenViewedAtOrBefore,
                        )
                }
            val fixedTimeActionRepository =
                object : ActionRepository by actionRepository {
                    override suspend fun countDue(
                        ownerId: Long,
                        now: Instant,
                    ): Int = actionRepository.countDue(ownerId = ownerId, now = fixedNow)
                }
            val fixedTimeApplication =
                koinApplication {
                    modules(
                        module {
                            single {
                                GetMyHomeService(
                                    tx = koinGet(),
                                    userRepository = userRepository,
                                    linkRepository = fixedTimeLinkRepository,
                                    actionRepository = fixedTimeActionRepository,
                                )
                            }
                        },
                    )
                }
            val fixedTimeService = koinGet<GetMyHomeService>(fixedTimeApplication.koin)
            afterSpec { fixedTimeApplication.close() }

            beforeTest {
                fixedNow =
                    Clock.System
                        .now()
                        .truncatedToSecond()!!
                userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                otherId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val shared = folderRepository.insert(FolderFixture.createSharedFolderOf(otherId))
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = shared.id!!, userId = userId),
                )
                ownLink = insertLink(ownerId = userId, createdAt = fixedNow - 1.hours, favoriteAt = fixedNow)
                insertLink(
                    ownerId = otherId,
                    createdAt = fixedNow - 2.hours,
                    folderId = shared.id,
                    favoriteAt = fixedNow,
                )
                insertLink(ownerId = userId, createdAt = fixedNow - 97.hours)
                insertAction(link = ownLink, reminderAt = fixedNow - 1.hours)
                actionRepository.insert(
                    ActionFixture.createRepeatingActionOf(
                        linkId = ownLink.id!!,
                        ownerId = userId,
                        reminderAt = fixedNow + 1.hours,
                    ),
                )
            }

            When("홈 요약에서 전체 링크를 조회하면") {
                Then("자기 링크와 멤버인 공유 폴더의 링크를 센다") {
                    service
                        .getMyHome(userId)
                        .linkCount shouldBe 3
                }
            }

            When("미가입 폴더와 공유가 해제된 폴더에도 다른 사용자의 링크가 있으면") {
                beforeTest {
                    val unjoined = folderRepository.insert(FolderFixture.createSharedFolderOf(otherId))
                    val unshared = folderRepository.insert(FolderFixture.createValidUnsharedFolder(otherId))
                    folderMemberRepository.insertIfAbsent(
                        FolderMemberFixture.createMember(folderId = unshared.id!!, userId = userId),
                    )
                    insertLink(ownerId = otherId, createdAt = fixedNow, folderId = unjoined.id)
                    insertLink(ownerId = otherId, createdAt = fixedNow, folderId = unshared.id)
                }

                Then("읽을 수 있는 링크만 센다") {
                    service
                        .getMyHome(userId)
                        .linkCount shouldBe 3
                }
            }

            When("홈 요약에서 즐겨찾기 링크를 조회하면") {
                Then("자기 링크와 멤버인 공유 폴더의 즐겨찾기를 센다") {
                    service
                        .getMyHome(userId)
                        .favoriteCount shouldBe 2
                }
            }

            When("기한이 지났거나 24시간 안에 돌아오는 미완료 액션을 조회하면") {
                Then("지난 액션과 다음 알림이 임박한 반복 액션을 센다") {
                    service
                        .getMyHome(userId)
                        .dueActionCount shouldBe 2
                }
            }

            When("완료·알림 없음·24시간 이후인 액션이 있으면") {
                beforeTest {
                    insertAction(link = ownLink, reminderAt = fixedNow - 2.hours, completedAt = fixedNow - 1.hours)
                    insertAction(link = ownLink, reminderAt = null)
                    insertAction(link = ownLink, reminderAt = fixedNow + 25.hours)
                }

                Then("기한 조건을 만족하는 미완료 액션만 센다") {
                    service
                        .getMyHome(userId)
                        .dueActionCount shouldBe 2
                }
            }

            When("알림 시각이 정확히 24시간 뒤인 미완료 액션이 있으면") {
                beforeTest { insertAction(link = ownLink, reminderAt = fixedNow + 24.hours) }

                Then("그 액션을 개수에서 제외한다") {
                    fixedTimeService
                        .getMyHome(userId)
                        .dueActionCount shouldBe 2
                }
            }

            When("알림 시각이 조회 시각과 같은 미완료 액션이 있으면") {
                beforeTest { insertAction(link = ownLink, reminderAt = fixedNow) }

                Then("그 액션도 센다") {
                    fixedTimeService
                        .getMyHome(userId)
                        .dueActionCount shouldBe 3
                }
            }

            When("홈 요약에서 최근 링크를 조회하면") {
                Then("96시간 안에 만든 자기 링크와 멤버인 공유 폴더의 링크를 센다") {
                    service
                        .getMyHome(userId)
                        .recentLinkCount shouldBe 2
                }
            }

            When("조회 시각 기준 정확히 96시간 전에 만든 링크가 있으면") {
                beforeTest { insertLink(ownerId = userId, createdAt = fixedNow - 96.hours) }

                Then("그 링크도 센다") {
                    fixedTimeService
                        .getMyHome(userId)
                        .recentLinkCount shouldBe 3
                }
            }

            When("96시간보다 오래된 북마크를 방금 가져왔으면") {
                beforeTest {
                    linkRepository.insert(
                        Link.createImported(
                            ownerId = userId,
                            folderId = null,
                            url = RandomFixture.randomUrl(),
                            title = RandomFixture.randomSentenceWithMax(50),
                            createdAt = fixedNow - 98.hours,
                        ),
                    )
                }

                Then("원래 저장일을 기준으로 최근 링크에서 제외한다") {
                    service
                        .getMyHome(userId)
                        .recentLinkCount shouldBe 2
                }
            }

            When("다른 사용자에게도 링크, 즐겨찾기, 액션이 있으면") {
                beforeTest {
                    val other = insertLink(ownerId = otherId, createdAt = fixedNow, favoriteAt = fixedNow)
                    insertAction(link = other, reminderAt = fixedNow - 1.hours)
                }

                Then("읽기 범위 밖의 링크와 다른 사용자의 액션을 제외한다") {
                    service.getMyHome(userId) shouldBe
                        GetMyHomeResponse(
                            linkCount = 3,
                            favoriteCount = 2,
                            recentLinkCount = 2,
                            dueActionCount = 2,
                            frequentLinkCount = 0,
                            forgottenLinkCount = 0,
                            failedLinkCount = 0,
                        )
                }
            }
        }

        Given("링크와 액션이 없는 사용자") {
            var userId = 0L

            beforeTest {
                userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
            }

            When("홈 요약을 조회하면") {
                Then("모든 개수가 0이다") {
                    service.getMyHome(userId) shouldBe
                        GetMyHomeResponse(
                            linkCount = 0,
                            favoriteCount = 0,
                            recentLinkCount = 0,
                            dueActionCount = 0,
                            frequentLinkCount = 0,
                            forgottenLinkCount = 0,
                            failedLinkCount = 0,
                        )
                }
            }
        }

        Given("자주 찾는 내 링크 두 개와 공유 링크 한 개, 잊고 있던 내 링크 세 개") {
            var userId = 0L
            lateinit var forgotten: Link

            suspend fun recordViews(
                link: Link,
                count: Int,
                viewedAt: Instant = now,
            ) {
                repeat(count) {
                    linkViewRepository.insert(
                        LinkViewFixture.createViewOf(linkId = link.id!!, userId = userId, viewedAt = viewedAt),
                    )
                }
            }

            beforeTest {
                userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val other =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val shared = folderRepository.insert(FolderFixture.createSharedFolderOf(other))
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = shared.id!!, userId = userId),
                )
                recordViews(insertLink(ownerId = userId, createdAt = now - 30.days), count = 4)
                recordViews(insertLink(ownerId = userId, createdAt = now - 30.days), count = 3)
                recordViews(insertLink(ownerId = other, createdAt = now - 30.days, folderId = shared.id), count = 3)
                recordViews(insertLink(ownerId = userId, createdAt = now - 30.days), count = 2)
                recordViews(
                    insertLink(ownerId = userId, createdAt = now - 30.days),
                    count = 3,
                    viewedAt = now - 15.days,
                )
                forgotten = insertLink(ownerId = userId, createdAt = now - 100.days)
                insertLink(ownerId = userId, createdAt = now - 120.days)
                recordViews(
                    insertLink(ownerId = userId, createdAt = now - 400.days),
                    count = 1,
                    viewedAt =
                        now - 150.days,
                )
                recordViews(
                    insertLink(ownerId = userId, createdAt = now - 120.days),
                    count = 1,
                    viewedAt =
                        now - 59.days,
                )
                insertLink(ownerId = userId, createdAt = now - 89.days)
                val excluded = insertLink(ownerId = userId, createdAt = now - 120.days)
                linkRepository.updateForgottenExclusion(linkId = excluded.id!!, forgottenExcludedAt = now)
                insertLink(ownerId = other, createdAt = now - 120.days, folderId = shared.id)
            }

            When("홈 요약을 조회하면") {
                Then("자주 찾는 링크와 잊고 있던 링크 개수가 각각 3이다") {
                    val home = service.getMyHome(userId)
                    home.frequentLinkCount shouldBe 3
                    home.forgottenLinkCount shouldBe 3
                }
            }

            When("잊고 있던 링크 하나를 제외한 뒤 조회하면") {
                beforeTest {
                    linkRepository.updateForgottenExclusion(
                        linkId = forgotten.id!!,
                        forgottenExcludedAt = now,
                    )
                }

                Then("잊고 있던 링크만 하나 줄어든다") {
                    val home = service.getMyHome(userId)
                    home.frequentLinkCount shouldBe 3
                    home.forgottenLinkCount shouldBe 2
                }
            }

            When("잊고 있던 링크 하나를 연 뒤 조회하면") {
                beforeTest { recordViews(forgotten, count = 1) }

                Then("잊고 있던 링크 개수가 2다") {
                    service
                        .getMyHome(userId)
                        .forgottenLinkCount shouldBe 2
                }
            }
        }

        Given("상태가 다양한 자기 링크와 다른 사용자의 실패 링크가 있는 사용자") {
            var userId = 0L
            lateinit var failedLink: Link

            beforeTest {
                userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val otherId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val shared =
                    folderRepository
                        .insert(FolderFixture.createSharedFolderOf(otherId))
                        .id!!
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = shared, userId = userId),
                )
                failedLink = insertLink(ownerId = userId, createdAt = now, status = LinkStatus.F)
                insertLink(ownerId = userId, createdAt = now, folderId = shared, status = LinkStatus.F)
                for (status in listOf(LinkStatus.A, LinkStatus.G, LinkStatus.C)) {
                    insertLink(ownerId = userId, createdAt = now, status = status)
                }
                insertLink(ownerId = otherId, createdAt = now, folderId = shared, status = LinkStatus.F)
                insertLink(ownerId = otherId, createdAt = now, status = LinkStatus.F)
            }

            When("홈 요약을 조회하면") {
                Then("자기 실패 링크 두 개를 센다") {
                    service
                        .getMyHome(userId)
                        .failedLinkCount shouldBe 2
                }
            }

            When("자기 실패 링크 하나가 다시 정리 중인 상태로 바뀌면") {
                beforeTest { linkRepository.update(failedLink.copyAiStatus(status = LinkStatus.G, lastAiJobId = null)) }

                Then("홈 요약에서 실패 링크가 하나 줄어든다") {
                    service
                        .getMyHome(userId)
                        .failedLinkCount shouldBe 1
                }
            }
        }

        Given("최근에 저장한 링크만 있고 열람 기록이 없는 사용자") {
            var userId = 0L

            beforeTest {
                userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                insertLink(ownerId = userId, createdAt = now - 1.days)
            }

            When("홈 요약을 조회하면") {
                Then("열람 기준 개수가 모두 0이다") {
                    val home = service.getMyHome(userId)
                    home.frequentLinkCount shouldBe 0
                    home.forgottenLinkCount shouldBe 0
                }
            }

            When("실패한 링크가 없이 홈 요약을 조회하면") {
                Then("실패 링크 개수가 0이다") {
                    service
                        .getMyHome(userId)
                        .failedLinkCount shouldBe 0
                }
            }
        }

        Given("존재하지 않는 사용자") {
            When("홈 요약을 조회하면") {
                val get = suspend { service.getMyHome(RandomFixture.randomId()) }

                Then("사용자를 찾을 수 없다는 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_NOT_FOUND.message) { get() }
                }
            }
        }
    })
