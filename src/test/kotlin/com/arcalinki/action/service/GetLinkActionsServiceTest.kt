package com.arcalinki.action.service

import com.arcalinki.action.domain.Action
import com.arcalinki.action.dto.LinkDetailActionQuery
import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe

class GetLinkActionsServiceTest :
    BaseServiceTest({
        val service = koinGet<GetLinkActionsService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val folderMemberRepository = koinGet<FolderMemberRepository>()
        val actionRepository = koinGet<ActionRepository>()

        fun Action.toExpectedItem(): LinkDetailActionQuery =
            LinkDetailActionQuery(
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
                actionRepository.insert(ActionFixture.createRandomActionOf(linkId = link.id!!, ownerId = owner.id!!))
                actionRepository.insert(
                    ActionFixture.createRandomActionOf(linkId = otherLink.id!!, ownerId = owner.id!!),
                )
                actionRepository.insert(ActionFixture.createRepeatingActionOf(linkId = link.id!!, ownerId = owner.id!!))
            }

            When("링크 주인이 조회하면") {
                Then("해당 링크의 모든 액션을 시간대와 함께 ID 오름차순으로 받는다") {
                    val response = service.getLinkActions(owner.id!!, link.id!!)
                    val stored =
                        actionRepository
                            .findAllByLinkId(link.id!!)
                            .sortedBy { it.id }

                    response.actions.size shouldBe 2
                    response.actions shouldBe stored.map { it.toExpectedItem() }
                }
            }

            When("공유 폴더의 멤버가 조회하면") {
                Then("링크 주인의 액션을 모두 받는다") {
                    val response = service.getLinkActions(member.id!!, link.id!!)
                    val stored =
                        actionRepository
                            .findAllByLinkId(link.id!!)
                            .sortedBy { it.id }

                    response.actions shouldBe stored.map { it.toExpectedItem() }
                }
            }

            When("공유 폴더의 멤버가 아닌 사용자가 조회하면") {
                val getActions = suspend { service.getLinkActions(outsider.id!!, link.id!!) }

                Then("링크 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_LINK_NOT_FOUND.message) {
                        getActions()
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
                actionRepository.insert(ActionFixture.createRandomActionOf(linkId = link.id!!, ownerId = owner.id!!))
            }

            When("주인이 아닌 사용자가 조회하면") {
                val getActions = suspend { service.getLinkActions(member.id!!, link.id!!) }

                Then("링크 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_LINK_NOT_FOUND.message) {
                        getActions()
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
                    val response = service.getLinkActions(link.ownerId, link.id!!)

                    actionRepository.findAllByLinkId(link.id!!) shouldBe emptyList()
                    response.actions shouldBe emptyList()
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
                val getActions = suspend { service.getLinkActions(user.id!!, linkId) }

                Then("링크 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_LINK_NOT_FOUND.message) {
                        getActions()
                    }
                }
            }
        }

        Given("존재하지 않는 로그인 사용자") {
            val loginId = RandomFixture.randomId()
            val linkId = RandomFixture.randomId()

            When("액션 목록을 조회하면") {
                val getActions = suspend { service.getLinkActions(loginId, linkId) }

                Then("사용자 없음 오류를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.ACTION_OWNER_NOT_FOUND.message) {
                        getActions()
                    }
                }
            }
        }
    })
