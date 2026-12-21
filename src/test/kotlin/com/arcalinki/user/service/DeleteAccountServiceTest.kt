package com.arcalinki.user.service

import com.arcalinki.auth.domain.RefreshToken
import com.arcalinki.auth.repository.RefreshTokenRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.config.SecurityConfig
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.domain.FolderMember
import com.arcalinki.foldermember.domain.MemberRole
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.StoredRefreshTokenFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.koinGet
import com.arcalinki.user.domain.User
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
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
                    userRepository
                        .findById(userId)
                        .shouldBeNull()
                }
            }

            When("다른 멤버가 있는 소유 공유 폴더가 있으면") {
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                val ownerId = requireNotNull(owner.id)
                val next = userRepository.insert(UserFixture.createRandomValidUser())
                val nextId = requireNotNull(next.id)
                val late = userRepository.insert(UserFixture.createRandomValidUser())
                val lateId = requireNotNull(late.id)

                val now =
                    Clock.System
                        .now()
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

                    folderMemberRepository
                        .findByFolderIdAndUserId(folderId, nextId)!!
                        .role shouldBe MemberRole.OWNER
                    folderMemberRepository
                        .findByFolderIdAndUserId(folderId, ownerId)
                        .shouldBeNull()
                    userRepository
                        .findById(ownerId)
                        .shouldBeNull()
                }
            }

            When("본인만 멤버인 소유 공유 폴더가 있으면") {
                val owner = userRepository.insert(UserFixture.createRandomValidUser())
                val ownerId = requireNotNull(owner.id)
                val now =
                    Clock.System
                        .now()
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

                    folderRepository
                        .findById(folderId)
                        .shouldBeNull()
                    folderMemberRepository
                        .findByFolderIdAndUserId(folderId, ownerId)
                        .shouldBeNull()
                    userRepository
                        .findById(ownerId)
                        .shouldBeNull()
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
                folderMemberRepository.insertIfAbsent(
                    FolderMemberFixture.createMember(folderId = transferred.id!!, userId = next.id!!),
                )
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
                    userRepository
                        .findById(original.id!!)
                        .shouldBeNull()
                    folderRepository
                        .findById(transferred.id!!)
                        ?.ownerId shouldBe next.id
                    folderMemberRepository
                        .findByFolderIdAndUserId(
                            folderId = transferred.id!!,
                            userId = next.id!!,
                        )?.role shouldBe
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
                val otherUserId =
                    requireNotNull(
                        userRepository
                            .insert(UserFixture.createRandomValidUser())
                            .id,
                    )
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
                    userTokens.forEach {
                        refreshTokenRepository
                            .findByToken(it.token)
                            .shouldBeNull()
                    }
                    refreshTokenRepository.findByToken(otherUserToken.token) shouldBe otherUserToken
                }
            }
        }
    })
