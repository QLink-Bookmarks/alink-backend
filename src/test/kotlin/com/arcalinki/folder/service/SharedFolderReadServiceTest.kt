package com.arcalinki.folder.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.service.GetLinkDetailService
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.getMemberLinkDetail
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.shouldBe
import kotlin.time.Clock

class SharedFolderReadServiceTest :
    BaseServiceTest({
        val userRepository = koinGet<UserRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val folderMemberRepository = koinGet<FolderMemberRepository>()
        val linkRepository = koinGet<LinkRepository>()
        val getFoldersService = koinGet<GetFoldersService>()
        val getLinkDetailService = koinGet<GetLinkDetailService>()

        Given("공유 폴더 조회 권한 테스트") {
            lateinit var owner: User
            lateinit var member: User

            beforeTest {
                owner = userRepository.insert(UserFixture.createRandomValidUser())
                member = userRepository.insert(UserFixture.createRandomValidUser())
            }

            When("공유 폴더 멤버가 폴더 목록을 조회하면") {
                lateinit var folder: Folder

                beforeTest {
                    folder =
                        folderRepository.insert(
                            FolderFixture.createFolderWith(
                                ownerId = owner.id!!,
                                sharedAt =
                                    Clock.System
                                        .now(),
                            ),
                        )
                    folderMemberRepository.insertIfAbsent(
                        FolderMemberFixture.createMember(
                            folderId = folder.id!!,
                            userId = member.id!!,
                            userName = member.nickname,
                        ),
                    )
                }

                val get =
                    suspend {
                        getFoldersService.getFolders(
                            loginId = member.id!!,
                            query = null,
                            order = "latest",
                            scrollRequest = ScrollRequest(size = 10),
                        )
                    }

                Then("본인이 소유하지 않은 공유 폴더가 소유자 정보와 함께 반환된다") {
                    val response = get()
                    val actual =
                        response.contents
                            .single { it.id == folder.id }

                    actual.ownerId shouldBe owner.id
                    actual.ownerNickname shouldBe owner.nickname
                    actual.isShared shouldBe true
                }
            }

            When("공유 폴더 멤버가 링크 상세를 조회하면") {
                lateinit var folder: Folder
                lateinit var link: Link

                beforeTest {
                    folder =
                        folderRepository.insert(
                            FolderFixture.createFolderWith(
                                ownerId = owner.id!!,
                                sharedAt =
                                    Clock.System
                                        .now(),
                            ),
                        )
                    folderMemberRepository.insertIfAbsent(
                        FolderMemberFixture.createMember(
                            folderId = folder.id!!,
                            userId = member.id!!,
                            userName = member.nickname,
                        ),
                    )
                    link =
                        linkRepository.insert(
                            LinkFixture.createRandomLinkOf(
                                ownerId = owner.id!!,
                                folderId = folder.id,
                            ),
                        )
                }

                val get = suspend { getLinkDetailService.getMemberLinkDetail(member.id!!, link.id!!) }

                Then("링크 상세 조회에 성공한다") {
                    val response = get()

                    response.id shouldBe link.id
                    response.folderId shouldBe folder.id
                }
            }

            When("공유 폴더 멤버가 아닌 사용자가 링크 상세를 조회하면") {
                lateinit var folder: Folder
                lateinit var link: Link

                beforeTest {
                    folder =
                        folderRepository.insert(
                            FolderFixture.createFolderWith(
                                ownerId = owner.id!!,
                                sharedAt =
                                    Clock.System
                                        .now(),
                            ),
                        )
                    link =
                        linkRepository.insert(
                            LinkFixture.createRandomLinkOf(
                                ownerId = owner.id!!,
                                folderId = folder.id,
                            ),
                        )
                }

                val get = suspend { getLinkDetailService.getPublicLinkDetail(link.id!!) }

                Then("찾을 수 없는 링크와 같은 예외를 반환한다") {
                    getLinkDetailService.getMemberLinkDetailOrNull(viewerId = member.id!!, linkId = link.id!!) shouldBe
                        null
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) {
                        get()
                    }
                }
            }
        }
    })
