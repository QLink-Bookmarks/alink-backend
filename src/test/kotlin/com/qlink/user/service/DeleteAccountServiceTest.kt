package com.qlink.user.service

import com.qlink.auth.domain.RefreshToken
import com.qlink.auth.repository.RefreshTokenRepository
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.config.SecurityConfig
import com.qlink.folder.domain.Folder
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.domain.FolderMember
import com.qlink.foldermember.domain.MemberRole
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.domain.Link
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.FolderMemberFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.StoredRefreshTokenFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.user.domain.User
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

class DeleteAccountServiceTest :
    BaseServiceTest({
        val service = koinGet<DeleteAccountService>()
        val userRepository = koinGet<UserRepository>()
        val folderRepository = koinGet<FolderRepository>()
        val folderMemberRepository = koinGet<FolderMemberRepository>()
        val refreshTokenRepository = koinGet<RefreshTokenRepository>()
        val securityConfig = koinGet<SecurityConfig>()

        Given("회원탈퇴 요청이 주어졌을 때") {
            When("개인 폴더만 가진 사용자가 탈퇴하면") {
                val user = userRepository.insert(UserFixture.createRandomValidUser())
                val userId = requireNotNull(user.id)
                folderRepository.insert(FolderFixture.createValidUnsharedFolder(userId))

                val withdraw =
                    suspend {
                        service.deleteAccount(userId)
                    }

                Then("사용자가 삭제된다") {
                    shouldNotThrow<BusinessException> { withdraw() }
                    userRepository.findById(userId).shouldBeNull()
                }
            }

            When("다른 멤버가 있는 소유 공유 폴더가 있으면") {
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                val ownerId = requireNotNull(owner.id)
                val next = userRepository.insert(UserFixture.createRandomValidUser())
                val nextId = requireNotNull(next.id)
                val late = userRepository.insert(UserFixture.createRandomValidUser())
                val lateId = requireNotNull(late.id)

                val now = Clock.System.now()
                val folder =
                    folderRepository.insert(
                        FolderFixture.createFolderWith(ownerId = ownerId, sharedAt = now),
                    )
                val folderId = requireNotNull(folder.id)
                folderMemberRepository.insertIfAbsent(
                    FolderMember.owner(folderId, ownerId, owner.nickname, now - 2.minutes),
                )
                folderMemberRepository.insertIfAbsent(
                    FolderMember.member(folderId, nextId, next.nickname, now - 1.minutes),
                )
                folderMemberRepository.insertIfAbsent(
                    FolderMember.member(folderId, lateId, late.nickname, now),
                )

                val withdraw =
                    suspend {
                        service.deleteAccount(ownerId)
                    }

                Then("owner 다음으로 join한 멤버에게 폴더가 위임된다") {
                    shouldNotThrow<BusinessException> { withdraw() }

                    val delegated = folderRepository.findById(folderId)
                    delegated.shouldNotBeNull()
                    delegated.ownerId shouldBe nextId

                    folderMemberRepository.findByFolderIdAndUserId(folderId, nextId)!!.role shouldBe MemberRole.OWNER
                    folderMemberRepository.findByFolderIdAndUserId(folderId, ownerId).shouldBeNull()
                    userRepository.findById(ownerId).shouldBeNull()
                }
            }

            When("본인만 멤버인 소유 공유 폴더가 있으면") {
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                val ownerId = requireNotNull(owner.id)
                val now = Clock.System.now()
                val folder =
                    folderRepository.insert(
                        FolderFixture.createFolderWith(ownerId = ownerId, sharedAt = now),
                    )
                val folderId = requireNotNull(folder.id)
                folderMemberRepository.insertIfAbsent(
                    FolderMember.owner(folderId, ownerId, owner.nickname, now),
                )

                val withdraw =
                    suspend {
                        service.deleteAccount(ownerId)
                    }

                Then("공유 폴더와 멤버가 삭제된다") {
                    shouldNotThrow<BusinessException> { withdraw() }

                    folderRepository.findById(folderId).shouldBeNull()
                    folderMemberRepository.findByFolderIdAndUserId(folderId, ownerId).shouldBeNull()
                    userRepository.findById(ownerId).shouldBeNull()
                }
            }

            When("로그인 사용자가 없으면") {
                val withdraw =
                    suspend {
                        service.deleteAccount(RandomFixture.randomId())
                    }

                Then("사용자 없음 예외가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.USER_NOT_FOUND.message) {
                        withdraw()
                    }
                }
            }
        }

        Given("공유 폴더 소유권을 위임한 이전 owner의 탈퇴 회귀 검사") {
            lateinit var original: User
            lateinit var next: User
            lateinit var transferred: Folder
            beforeTest {
                original = userRepository.insert(UserFixture.createRandomValidUser())
                next = userRepository.insert(UserFixture.createRandomValidUser())
                transferred = folderRepository.insert(FolderFixture.createSharedFolderOf(original.id!!))
                folderMemberRepository.insertIfAbsent(FolderMemberFixture.createMember(folderId = transferred.id!!, userId = next.id!!))
                folderRepository.update(transferred.delegateTo(next.id!!))
                folderMemberRepository.updateRole(
                    folderId = transferred.id!!,
                    userId = next.id!!,
                    role = MemberRole.OWNER,
                )
            }
            When("이전 owner가 회원 탈퇴하면 (회귀)") {
                val withdraw = suspend { service.deleteAccount(original.id!!) }
                Then("새 소유자 폴더와 멤버는 유지된다") {
                    shouldNotThrow<BusinessException> { withdraw() }
                    userRepository.findById(original.id!!).shouldBeNull()
                    folderRepository.findById(transferred.id!!)?.ownerId shouldBe next.id
                    folderMemberRepository.findByFolderIdAndUserId(folderId = transferred.id!!, userId = next.id!!)?.role shouldBe
                        MemberRole.OWNER
                }
            }
        }

        Given("refresh token이 저장된 사용자가 탈퇴할 때") {
            lateinit var user: User
            lateinit var userTokens: List<RefreshToken>
            lateinit var otherUserToken: RefreshToken

            beforeTest {
                user = userRepository.insert(UserFixture.createRandomValidUser())
                val loginId = requireNotNull(user.id)
                val otherUserId = requireNotNull(userRepository.insert(UserFixture.createRandomValidUser()).id)
                userTokens =
                    List(2) {
                        StoredRefreshTokenFixture.insertLatest(
                            refreshTokenRepository = refreshTokenRepository,
                            securityConfig = securityConfig,
                            userId = loginId,
                            familyId = StoredRefreshTokenFixture.randomFamilyId(),
                        )
                    }
                otherUserToken =
                    StoredRefreshTokenFixture.insertLatest(
                        refreshTokenRepository = refreshTokenRepository,
                        securityConfig = securityConfig,
                        userId = otherUserId,
                        familyId = StoredRefreshTokenFixture.randomFamilyId(),
                    )
            }

            When("탈퇴하면") {
                val withdraw = suspend { service.deleteAccount(requireNotNull(user.id)) }

                Then("그 사용자의 refresh token이 모두 삭제되고 다른 사용자의 token은 그대로다") {
                    shouldNotThrow<BusinessException> { withdraw() }
                    userTokens.forEach { refreshTokenRepository.findByToken(it.token).shouldBeNull() }
                    refreshTokenRepository.findByToken(otherUserToken.token) shouldBe otherUserToken
                }
            }
        }

        Given("멤버가 있는 공유 폴더와 탈퇴할 사용자") {
            val versions = koinGet<LinkVersionRepository>()
            val links = koinGet<LinkRepository>()

            var ownerId = 0L
            var memberId = 0L
            var otherId = 0L
            lateinit var folder: Folder
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                memberId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                otherId = userRepository.insert(UserFixture.createRandomValidUser()).id!!
                folder = folderRepository.insert(FolderFixture.createSharedFolderOf(ownerId))
                folderMemberRepository.insertIfAbsent(FolderMemberFixture.createOwnerMember(folderId = folder.id!!, userId = ownerId))
                folderMemberRepository.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = memberId))
            }

            When("공유 폴더에 링크를 저장한 멤버가 탈퇴하면") {
                beforeTest {
                    folderMemberRepository.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = otherId))
                    links.insert(LinkFixture.createRandomLinkOf(ownerId = memberId, folderId = folder.id))
                }

                val action =
                    suspend {
                        service.deleteAccount(memberId)
                    }
                Then("소유자와 다른 멤버의 버전이 오른다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(otherId) shouldBe 1L
                }
            }

            When("공유 폴더에서 나가며 링크를 남긴 사용자가 탈퇴하면") {
                beforeTest {
                    link = links.insert(LinkFixture.createRandomLinkOf(ownerId = otherId, folderId = folder.id))
                }

                val action =
                    suspend {
                        service.deleteAccount(otherId)
                    }
                Then("링크가 삭제되고 현재 소유자와 멤버의 버전이 오른다") {
                    shouldNotThrow<BusinessException> { action() }
                    links.findById(link.id!!) shouldBe null
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("공유 폴더 소유자가 탈퇴하면") {
                val action =
                    suspend {
                        service.deleteAccount(ownerId)
                    }
                Then("남은 멤버의 버전이 오른다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(memberId) shouldBe 1L
                }
            }
        }
    })
