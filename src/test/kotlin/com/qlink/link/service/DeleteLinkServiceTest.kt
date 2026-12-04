package com.qlink.link.service

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.domain.Link
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.FolderMemberFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.user.domain.User
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class DeleteLinkServiceTest :
    BaseServiceTest({
        val deleteLinkService = koinGet<DeleteLinkService>()
        val getLinkDetailService = koinGet<GetLinkDetailService>()
        val userRepository = koinGet<UserRepository>()
        val linkRepository = koinGet<LinkRepository>()

        Given("링크 삭제 서비스 테스트") {
            lateinit var user: User
            lateinit var otherUser: User
            lateinit var link: Link
            lateinit var otherUserLink: Link

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                otherUser = userRepository.insert(UserFixture.createRandomValidUser())
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = user.id!!,
                        ),
                    )
                otherUserLink =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = otherUser.id!!,
                        ),
                    )
            }

            When("본인 링크 삭제를") {
                val delete =
                    suspend {
                        deleteLinkService.deleteLink(user.id!!, link.id!!)
                    }

                Then("성공하고 상세 조회에서 제외된다") {
                    val linkId = link.id!!

                    shouldNotThrow<BusinessException> {
                        delete()
                    }

                    linkRepository.findById(linkId) shouldBe null

                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) {
                        getLinkDetailService.getPublicLinkDetail(linkId)
                    }
                }
            }

            When("로그인 사용자가 없으면") {
                val invalidUserId = RandomFixture.randomId()
                val delete =
                    suspend {
                        deleteLinkService.deleteLink(invalidUserId, link.id!!)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) {
                        delete()
                    }
                }
            }

            When("없는 링크 삭제를") {
                val invalidLinkId = RandomFixture.randomId()
                val delete =
                    suspend {
                        deleteLinkService.deleteLink(user.id!!, invalidLinkId)
                    }

                Then("성공한다") {
                    shouldNotThrow<BusinessException> {
                        delete()
                    }
                }
            }

            When("다른 사용자의 링크 삭제를") {
                val delete =
                    suspend {
                        deleteLinkService.deleteLink(user.id!!, otherUserLink.id!!)
                    }

                Then("예외를 반환한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_DIFFERENT_OWNER.message) {
                        delete()
                    }
                }
            }
        }

        Given("공유 폴더에 링크를 저장한 사용자") {
            val versions = koinGet<LinkVersionRepository>()
            val folders = koinGet<FolderRepository>()
            val members = koinGet<FolderMemberRepository>()

            var ownerId = 0L
            var memberId = 0L
            var otherId = 0L
            var folderId = 0L
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                memberId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                otherId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                folderId = folders.insert(FolderFixture.createSharedFolderOf(ownerId)).id!!
                members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folderId, userId = memberId))
                link =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = ownerId,
                            folderId = folderId,
                            thumbnailUrl = null,
                            sourceType = LinkFixture.randomRequestSourceType(),
                        ),
                    )
            }

            When("공유 폴더의 링크를 삭제하면") {
                val delete = suspend { deleteLinkService.deleteLink(ownerId, link.id!!) }
                Then("소유자와 멤버의 버전이 오르고 다른 사용자의 버전은 유지된다") {
                    shouldNotThrow<BusinessException> { delete() }
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                    versions.findVersion(otherId) shouldBe 0L
                }
            }
        }
    })
