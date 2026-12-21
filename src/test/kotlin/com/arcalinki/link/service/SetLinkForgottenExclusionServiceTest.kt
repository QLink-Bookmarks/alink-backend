package com.arcalinki.link.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkView
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.repository.LinkViewRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.LinkViewFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class SetLinkForgottenExclusionServiceTest :
    BaseServiceTest({
        val service = koinGet<SetLinkForgottenExclusionService>()
        val linkRepository = koinGet<LinkRepository>()
        val viewRepository = koinGet<LinkViewRepository>()
        val userRepository = koinGet<UserRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val memberRepository = koinGet<FolderMemberRepository>()

        Given("저장한 지 90일이 지났고 60일 동안 열지 않은 자기 링크") {
            lateinit var link: Link
            lateinit var view: LinkView

            beforeTest {
                val ownerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val folder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(ownerId))
                val now =
                    Clock.System
                        .now()
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = ownerId,
                            folderId = folder.id,
                            favoriteAt = RandomFixture.randomPastInstant(),
                            createdAt = now - 120.days,
                        ),
                    )
                val linkId = link.id!!
                viewRepository.insert(
                    LinkViewFixture.createViewOf(
                        linkId = linkId,
                        userId = ownerId,
                        viewedAt =
                            now - 61.days,
                    ),
                )
                view =
                    viewRepository
                        .findAllByLinkId(linkId)
                        .single()
            }

            When("잊고 있던 링크에서 제외하면") {
                val exclude =
                    suspend {
                        service.setForgottenExclusion(
                            loginId = link.ownerId,
                            linkId = link.id!!,
                            isExcluded = true,
                        )
                    }

                Then("링크에 제외 시각을 저장한다") {
                    shouldNotThrow<BusinessException> { exclude() }
                    linkRepository
                        .findById(link.id!!)!!
                        .forgottenExcludedAt
                        .shouldNotBeNull()
                }
            }

            When("같은 링크를 연달아 두 번 제외하면") {
                val exclude =
                    suspend {
                        service.setForgottenExclusion(
                            loginId = link.ownerId,
                            linkId = link.id!!,
                            isExcluded = true,
                        )
                    }

                Then("처음 제외 시각이 유지된다") {
                    shouldNotThrow<BusinessException> { exclude() }
                    val excludedAt =
                        linkRepository
                            .findById(link.id!!)!!
                            .forgottenExcludedAt
                            .shouldNotBeNull()
                    shouldNotThrow<BusinessException> { exclude() }

                    linkRepository
                        .findById(link.id!!)!!
                        .forgottenExcludedAt shouldBe excludedAt
                }
            }

            When("제외한 링크를 제외하지 않음으로 바꾸면") {
                beforeTest {
                    linkRepository.updateForgottenExclusion(
                        linkId = link.id!!,
                        forgottenExcludedAt = RandomFixture.randomPastInstant(),
                    )
                }

                val include =
                    suspend {
                        service.setForgottenExclusion(
                            loginId = link.ownerId,
                            linkId = link.id!!,
                            isExcluded = false,
                        )
                    }

                Then("제외 시각이 비워진다") {
                    shouldNotThrow<BusinessException> { include() }
                    linkRepository
                        .findById(link.id!!)!!
                        .forgottenExcludedAt shouldBe null
                }
            }

            When("링크를 제외하며 제목·폴더·바로가기·수정 시각과 열람 기록을 확인하면") {
                val exclude =
                    suspend {
                        service.setForgottenExclusion(
                            loginId = link.ownerId,
                            linkId = link.id!!,
                            isExcluded = true,
                        )
                    }

                Then("제외 이외의 기존 값과 열람 기록이 유지된다") {
                    shouldNotThrow<BusinessException> { exclude() }
                    val stored = linkRepository.findById(link.id!!)!!
                    val storedView =
                        viewRepository
                            .findAllByLinkId(link.id!!)
                            .single()

                    stored.title shouldBe link.title
                    stored.folderId shouldBe link.folderId
                    stored.favoriteAt shouldBe link.favoriteAt
                    stored.updatedAt shouldBe link.updatedAt
                    storedView.id shouldBe view.id
                    storedView.userId shouldBe view.userId
                    storedView.viewedAt shouldBe view.viewedAt
                }
            }

            When("존재하지 않는 링크를 제외하면") {
                val exclude =
                    suspend {
                        service.setForgottenExclusion(
                            loginId = link.ownerId,
                            linkId = RandomFixture.randomId(),
                            isExcluded = true,
                        )
                    }

                Then("링크를 찾을 수 없다는 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) { exclude() }
                }
            }

            When("존재하지 않는 사용자로 링크를 제외하면") {
                val exclude =
                    suspend {
                        service.setForgottenExclusion(
                            loginId = RandomFixture.randomId(),
                            linkId = link.id!!,
                            isExcluded = true,
                        )
                    }

                Then("사용자를 찾을 수 없다는 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) { exclude() }
                }
            }
        }

        Given("공유 폴더의 멤버와 다른 멤버가 소유한 링크") {
            lateinit var link: Link
            var memberId = 0L

            beforeTest {
                val ownerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                memberId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val folder = folderRepository.insert(FolderFixture.createSharedFolderOf(ownerId))
                memberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = folder.id!!, userId = memberId),
                )
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = folder.id))
            }

            When("공유 폴더 멤버가 다른 사람의 링크를 제외하면") {
                val exclude =
                    suspend { service.setForgottenExclusion(loginId = memberId, linkId = link.id!!, isExcluded = true) }

                Then("다른 소유자라는 예외가 발생하고 제외 시각은 저장되지 않는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_DIFFERENT_OWNER.message) { exclude() }
                    linkRepository
                        .findById(link.id!!)!!
                        .forgottenExcludedAt shouldBe null
                }
            }
        }
    })
