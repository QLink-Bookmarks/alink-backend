package com.arcalinki.link.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.repository.LinkViewRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.time.Clock
import kotlin.time.Duration.Companion.microseconds

class RecordLinkViewServiceTest :
    BaseServiceTest({
        val service = koinGet<RecordLinkViewService>()
        val linkRepository = koinGet<LinkRepository>()
        val viewRepository = koinGet<LinkViewRepository>()
        val userRepository = koinGet<UserRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val memberRepository = koinGet<FolderMemberRepository>()
        val tx = koinGet<TransactionRunner>()

        Given("자기 링크를 가진 사용자") {
            lateinit var link: Link

            beforeTest {
                val userId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                link = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = userId))
            }

            When("링크 열람을 기록하면") {
                val record = suspend { service.recordView(loginId = link.ownerId, linkId = link.id!!) }

                Then("호출한 사용자와 링크의 기록이 요청 시각으로 한 줄 저장된다") {
                    val before =
                        Clock.System
                            .now() - 1.microseconds
                    shouldNotThrow<BusinessException> { record() }
                    val after =
                        Clock.System
                            .now() + 1.microseconds
                    val view =
                        viewRepository
                            .findAllByLinkId(link.id!!)
                            .single()

                    view.userId shouldBe link.ownerId
                    view.linkId shouldBe link.id
                    (view.viewedAt in before..after) shouldBe true
                }
            }

            When("같은 링크 열람을 연달아 세 번 기록하면") {
                val record = suspend { repeat(3) { service.recordView(loginId = link.ownerId, linkId = link.id!!) } }

                Then("열람 기록이 세 줄 저장된다") {
                    shouldNotThrow<BusinessException> { record() }
                    viewRepository.findAllByLinkId(link.id!!) shouldHaveSize 3
                }
            }

            When("첫 링크를 연 직후 다른 링크를 열면") {
                lateinit var otherLink: Link

                beforeTest {
                    otherLink = linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = link.ownerId))
                }

                val record =
                    suspend {
                        service.recordView(loginId = link.ownerId, linkId = link.id!!)
                        service.recordView(loginId = link.ownerId, linkId = otherLink.id!!)
                    }

                Then("두 링크에 각각 한 줄씩 저장된다") {
                    shouldNotThrow<BusinessException> { record() }
                    viewRepository
                        .findAllByLinkId(link.id!!)
                        .single()
                        .userId shouldBe link.ownerId
                    viewRepository
                        .findAllByLinkId(otherLink.id!!)
                        .single()
                        .userId shouldBe link.ownerId
                }
            }

            When("존재하지 않는 링크 열람을 기록하면") {
                val record = suspend { service.recordView(loginId = link.ownerId, linkId = RandomFixture.randomId()) }

                Then("링크를 찾을 수 없다는 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) { record() }
                }
            }

            When("존재하지 않는 사용자로 열람을 기록하면") {
                val record = suspend { service.recordView(loginId = RandomFixture.randomId(), linkId = link.id!!) }

                Then("사용자를 찾을 수 없다는 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) { record() }
                }
            }
        }

        Given("별도 트랜잭션에서 열 수 있는 자기 링크") {
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                link =
                    CoroutineScope(Dispatchers.IO)
                        .async {
                            tx.required {
                                val userId =
                                    userRepository
                                        .insert(UserFixture.createRandomValidUser())
                                        .id!!
                                linkRepository.insert(LinkFixture.createRandomLinkOf(ownerId = userId))
                            }
                        }.await()
            }

            afterTest { (testCase, _) ->
                if (testCase.type != TestType.Test) return@afterTest
                CoroutineScope(Dispatchers.IO)
                    .async { tx.required { userRepository.deleteById(link.ownerId) } }
                    .await()
            }

            When("같은 링크에 대한 열람 요청을 동시에 두 번 보내면") {
                val record: suspend () -> Unit = {
                    CoroutineScope(Dispatchers.IO)
                        .async {
                            coroutineScope {
                                List(
                                    2,
                                ) {
                                    async {
                                        service.recordView(
                                            loginId = link.ownerId,
                                            linkId = link.id!!,
                                        )
                                    }
                                }.awaitAll()
                            }
                        }.await()
                }

                Then("두 요청이 모두 성공하고 두 줄이 저장된다") {
                    shouldNotThrow<BusinessException> { record() }
                    viewRepository.findAllByLinkId(link.id!!) shouldHaveSize 2
                }
            }
        }

        Given("공유 폴더에 링크를 넣은 소유자와 멤버, 멤버가 아닌 사용자") {
            lateinit var privateLink: Link
            lateinit var sharedLink: Link
            var memberId = 0L
            var nonMemberId = 0L

            beforeTest {
                val ownerId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                memberId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                nonMemberId =
                    userRepository
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                val privateFolder = folderRepository.insert(FolderFixture.createValidUnsharedFolder(ownerId))
                val sharedFolder =
                    folderRepository.insert(
                        FolderFixture.createFolderWith(
                            ownerId = ownerId,
                            sharedAt = RandomFixture.randomPastInstant(),
                            isPublic = true,
                        ),
                    )
                memberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = sharedFolder.id!!, userId = memberId),
                )
                privateLink =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = privateFolder.id),
                    )
                sharedLink =
                    linkRepository.insert(
                        LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = sharedFolder.id, isPublic = true),
                    )
            }

            When("멤버가 공유 폴더의 링크 열람을 기록하면") {
                val record = suspend { service.recordView(loginId = memberId, linkId = sharedLink.id!!) }

                Then("호출한 멤버의 기록만 저장된다") {
                    shouldNotThrow<BusinessException> { record() }
                    viewRepository
                        .findAllByLinkId(sharedLink.id!!)
                        .single()
                        .userId shouldBe memberId
                }
            }

            When("다른 사용자의 비공유 폴더 링크 열람을 기록하면") {
                val record = suspend { service.recordView(loginId = nonMemberId, linkId = privateLink.id!!) }

                Then("링크를 찾을 수 없다는 예외가 발생하고 기록은 저장되지 않는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) { record() }
                    viewRepository
                        .findAllByLinkId(privateLink.id!!)
                        .shouldBeEmpty()
                }
            }

            When("멤버가 아닌 사용자가 공개 링크 열람을 기록하면") {
                val record = suspend { service.recordView(loginId = nonMemberId, linkId = sharedLink.id!!) }

                Then("링크를 찾을 수 없다는 예외가 발생하고 기록은 저장되지 않는다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_NOT_FOUND.message) { record() }
                    viewRepository
                        .findAllByLinkId(sharedLink.id!!)
                        .shouldBeEmpty()
                }
            }
        }
    })
