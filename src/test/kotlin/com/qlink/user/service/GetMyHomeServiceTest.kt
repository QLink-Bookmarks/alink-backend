package com.qlink.user.service

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.domain.Link
import com.qlink.link.repository.LinkRepository
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.FolderMemberFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.TodoFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.support.truncatedToSecond
import com.qlink.todo.repository.TodoRepository
import com.qlink.user.dto.GetMyHomeResponse
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class GetMyHomeServiceTest :
    BaseServiceTest({
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val todoRepository = koinGet<TodoRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val folderMemberRepository = koinGet<FolderMemberRepository>()
        val now = Clock.System.now().truncatedToSecond()!!
        val fixedTimeApplication =
            koinApplication {
                modules(
                    module {
                        single {
                            GetMyHomeService(
                                tx = koinGet(),
                                userRepository = userRepository,
                                linkRepository = linkRepository,
                                todoRepository = todoRepository,
                                clock =
                                    object : Clock {
                                        override fun now(): Instant = now
                                    },
                            )
                        }
                    },
                )
            }
        val service = koinGet<GetMyHomeService>(fixedTimeApplication.koin)
        afterSpec { fixedTimeApplication.close() }

        suspend fun insertLink(
            ownerId: Long,
            createdAt: Instant,
            folderId: Long? = null,
            favoriteAt: Instant? = null,
        ): Link =
            linkRepository.insert(
                LinkFixture.createRandomLinkOf(
                    ownerId = ownerId,
                    folderId = folderId,
                    createdAt = createdAt,
                    favoriteAt = favoriteAt,
                ),
            )

        suspend fun insertTodo(
            link: Link,
            reminderAt: Instant?,
            completedAt: Instant? = null,
        ) = todoRepository.insert(
            TodoFixture.createRandomTodoOf(
                linkId = link.id!!,
                ownerId = link.ownerId,
                reminderAt = reminderAt,
                completedAt = completedAt,
            ),
        )

        Given("자기 링크와 공유 폴더 링크, 즐겨찾기, 액션이 있는 사용자") {
            var userId = 0L
            var otherId = 0L
            lateinit var ownLink: Link

            beforeTest {
                userId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                otherId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                val shared = folderRepository.insert(FolderFixture.createSharedFolderOf(otherId))
                folderMemberRepository.insertIfAbsent(FolderMemberFixture.createMember(folderId = shared.id!!, userId = userId))
                ownLink = insertLink(ownerId = userId, createdAt = now - 1.hours, favoriteAt = now)
                insertLink(ownerId = otherId, createdAt = now - 2.hours, folderId = shared.id, favoriteAt = now)
                insertLink(ownerId = userId, createdAt = now - 97.hours)
                insertTodo(link = ownLink, reminderAt = now - 1.hours)
                todoRepository.insert(
                    TodoFixture.createRepeatingTodoOf(
                        linkId = ownLink.id!!,
                        ownerId = userId,
                        reminderAt = now + 1.hours,
                    ),
                )
            }

            When("홈 요약에서 전체 링크를 조회하면") {
                Then("자기 링크와 멤버인 공유 폴더의 링크를 센다") {
                    service.getMyHome(userId).linkCount shouldBe 3
                }
            }

            When("미가입 폴더와 공유가 해제된 폴더에도 다른 사용자의 링크가 있으면") {
                beforeTest {
                    val unjoined = folderRepository.insert(FolderFixture.createSharedFolderOf(otherId))
                    val unshared = folderRepository.insert(FolderFixture.createValidUnsharedFolder(otherId))
                    folderMemberRepository.insertIfAbsent(FolderMemberFixture.createMember(folderId = unshared.id!!, userId = userId))
                    insertLink(ownerId = otherId, createdAt = now, folderId = unjoined.id)
                    insertLink(ownerId = otherId, createdAt = now, folderId = unshared.id)
                }

                Then("읽을 수 있는 링크만 센다") {
                    service.getMyHome(userId).linkCount shouldBe 3
                }
            }

            When("홈 요약에서 즐겨찾기 링크를 조회하면") {
                Then("자기 링크와 멤버인 공유 폴더의 즐겨찾기를 센다") {
                    service.getMyHome(userId).favoriteCount shouldBe 2
                }
            }

            When("기한이 지났거나 24시간 안에 돌아오는 미완료 액션을 조회하면") {
                Then("지난 액션과 다음 알림이 임박한 반복 액션을 센다") {
                    service.getMyHome(userId).dueTodoCount shouldBe 2
                }
            }

            When("완료·알림 없음·24시간 이후인 액션이 있으면") {
                beforeTest {
                    insertTodo(link = ownLink, reminderAt = now - 2.hours, completedAt = now - 1.hours)
                    insertTodo(link = ownLink, reminderAt = null)
                    insertTodo(link = ownLink, reminderAt = now + 25.hours)
                }

                Then("기한 조건을 만족하는 미완료 액션만 센다") {
                    service.getMyHome(userId).dueTodoCount shouldBe 2
                }
            }

            When("알림 시각이 정확히 24시간 뒤인 미완료 액션이 있으면") {
                beforeTest { insertTodo(link = ownLink, reminderAt = now + 24.hours) }

                Then("그 액션을 개수에서 제외한다") {
                    service.getMyHome(userId).dueTodoCount shouldBe 2
                }
            }

            When("알림 시각이 조회 시각과 같은 미완료 액션이 있으면") {
                beforeTest { insertTodo(link = ownLink, reminderAt = now) }

                Then("그 액션도 센다") {
                    service.getMyHome(userId).dueTodoCount shouldBe 3
                }
            }

            When("홈 요약에서 최근 링크를 조회하면") {
                Then("96시간 안에 만든 자기 링크와 멤버인 공유 폴더의 링크를 센다") {
                    service.getMyHome(userId).recentLinkCount shouldBe 2
                }
            }

            When("조회 시각 기준 정확히 96시간 전에 만든 링크가 있으면") {
                beforeTest { insertLink(ownerId = userId, createdAt = now - 96.hours) }

                Then("그 링크도 센다") {
                    service.getMyHome(userId).recentLinkCount shouldBe 3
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
                            createdAt = now - 98.hours,
                        ),
                    )
                }

                Then("원래 저장일을 기준으로 최근 링크에서 제외한다") {
                    service.getMyHome(userId).recentLinkCount shouldBe 2
                }
            }

            When("다른 사용자에게도 링크, 즐겨찾기, 액션이 있으면") {
                beforeTest {
                    val other = insertLink(ownerId = otherId, createdAt = now, favoriteAt = now)
                    insertTodo(link = other, reminderAt = now - 1.hours)
                }

                Then("읽기 범위 밖의 링크와 다른 사용자의 액션을 제외한다") {
                    service.getMyHome(userId) shouldBe
                        GetMyHomeResponse(linkCount = 3, favoriteCount = 2, recentLinkCount = 2, dueTodoCount = 2)
                }
            }
        }

        Given("링크와 액션이 없는 사용자") {
            var userId = 0L

            beforeTest { userId = userRepository.insert(UserFixture.createRandomValidUser()).id!! }

            When("홈 요약을 조회하면") {
                Then("모든 개수가 0이다") {
                    koinGet<GetMyHomeService>().getMyHome(userId) shouldBe
                        GetMyHomeResponse(linkCount = 0, favoriteCount = 0, recentLinkCount = 0, dueTodoCount = 0)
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
