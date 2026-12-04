package com.qlink.folder.service

import com.qlink.common.error.BusinessException
import com.qlink.folder.domain.Folder
import com.qlink.folder.dto.AcceptFolderInvitationRequest
import com.qlink.folder.dto.CreateFolderInvitationRequest
import com.qlink.folder.dto.CreateFolderRequest
import com.qlink.folder.dto.UpdateFolderRequest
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
import com.qlink.user.repository.UserRepository
import com.qlink.user.service.DeleteAccountService
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class FolderLinkVersionServiceTest :
    BaseServiceTest({
        val versions = koinGet<LinkVersionRepository>()
        val users = koinGet<UserRepository>()
        val folders = koinGet<FolderRepository>()
        val members = koinGet<FolderMemberRepository>()
        val links = koinGet<LinkRepository>()

        Given("소유자와 멤버가 있고 링크가 저장된 공유 폴더") {
            var ownerId = 0L
            var memberId = 0L
            var otherId = 0L
            lateinit var folder: Folder
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = users.insert(UserFixture.createRandomValidUser()).id!!
                memberId = users.insert(UserFixture.createRandomValidUser()).id!!
                otherId = users.insert(UserFixture.createRandomValidUser()).id!!
                folder = folders.insert(FolderFixture.createSharedFolderOf(ownerId))
                members.insertIfAbsent(FolderMemberFixture.createOwnerMember(folderId = folder.id!!, userId = ownerId))
                members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = memberId))
                link = links.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = folder.id))
            }

            When("새 폴더를 만들면") {
                Then("소유자의 버전이 오른다") {
                    val request = CreateFolderRequest(name = RandomFixture.randomSentenceWithMax(100))
                    koinGet<CreateFolderService>().createFolder(ownerId, request)
                    versions.findVersion(ownerId) shouldBe 1L
                }
            }

            When("공유 폴더의 이름이나 이모지를 바꾸면") {
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = UpdateFolderRequest(name = RandomFixture.randomSentenceWithMax(100), emoji = RandomFixture.randomEmoji())
                    koinGet<UpdateFolderService>().updateFolder(ownerId, folder.id!!, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("공유를 끄면") {
                Then("소유자와 이전 멤버의 버전이 오른다") {
                    val request = UpdateFolderRequest(name = folder.name, emoji = folder.emoji, isShared = false)
                    koinGet<UpdateFolderService>().updateFolder(ownerId, folder.id!!, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("멤버 행이 남아 있는 폴더의 공유를 다시 켜면") {
                beforeTest {
                    folders.update(folder.update(name = folder.name, emoji = folder.emoji, sharedAt = null))
                }

                Then("소유자와 다시 읽을 수 있게 된 멤버의 버전이 오른다") {
                    val request = UpdateFolderRequest(name = folder.name, emoji = folder.emoji, isShared = true)
                    koinGet<UpdateFolderService>().updateFolder(ownerId, folder.id!!, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("링크와 폴더를 함께 삭제하면") {
                val action =
                    suspend {
                        koinGet<DeleteFolderService>().deleteFolder(loginId = ownerId, folderId = folder.id!!, onDelete = "cascade")
                    }
                Then("소유자와 멤버의 버전이 오른다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("개인 폴더 링크를 공유 폴더로 옮기며 개인 폴더를 삭제하면") {
                lateinit var source: Folder
                beforeTest {
                    source = folders.insert(FolderFixture.createValidUnsharedFolder(ownerId))
                    links.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = source.id))
                }

                val delete =
                    suspend {
                        koinGet<DeleteFolderService>().deleteFolder(
                            loginId = ownerId,
                            folderId = source.id!!,
                            onDelete = "move",
                            targetFolderId = folder.id,
                        )
                    }
                Then("대상 폴더 멤버의 버전도 오른다") {
                    shouldNotThrow<BusinessException> { delete() }
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("초대를 받은 사용자가 가입하면") {
                Then("가입한 사용자의 버전이 오른다") {
                    val invitation =
                        koinGet<CreateFolderInvitationService>()
                            .createInvitation(ownerId, folder.id!!, CreateFolderInvitationRequest())
                            .invitation
                    koinGet<AcceptFolderInvitationService>().acceptInvitation(
                        otherId,
                        folder.id!!,
                        AcceptFolderInvitationRequest(invitation),
                    )
                    versions.findVersion(otherId) shouldBe 1L
                }
            }

            When("멤버가 스스로 나가면") {
                val action =
                    suspend {
                        koinGet<DeleteFolderMemberService>().deleteMember(loginId = memberId, folderId = folder.id!!, memberId = memberId)
                    }
                Then("나간 멤버의 버전이 오른다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("소유자가 멤버를 내보내면") {
                val action =
                    suspend {
                        koinGet<DeleteFolderMemberService>().deleteMember(loginId = ownerId, folderId = folder.id!!, memberId = memberId)
                    }
                Then("내보낸 멤버의 버전이 오른다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("폴더 소유권을 넘기면") {
                val action =
                    suspend {
                        koinGet<TransferFolderOwnerService>().transferOwner(loginId = ownerId, folderId = folder.id!!, ownerId = memberId)
                    }
                Then("이전 소유자의 버전이 오른다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(ownerId) shouldBe 1L
                }
            }

            When("공유 폴더에 링크를 저장한 멤버가 탈퇴하면") {
                beforeTest {
                    members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = otherId))
                    links.insert(LinkFixture.createRandomLinkOf(ownerId = memberId, folderId = folder.id))
                }

                val action =
                    suspend {
                        koinGet<DeleteAccountService>().deleteAccount(memberId)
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
                        koinGet<DeleteAccountService>().deleteAccount(otherId)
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
                        koinGet<DeleteAccountService>().deleteAccount(ownerId)
                    }
                Then("남은 멤버의 버전이 오른다") {
                    shouldNotThrow<BusinessException> { action() }
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("폴더 공개 설정만 바꾸면") {
                Then("소유자와 멤버의 버전이 유지된다") {
                    koinGet<SetFolderPrivacyService>().setPrivacy(loginId = ownerId, folderId = folder.id!!, isPublic = true)
                    versions.findVersion(ownerId) shouldBe 0L
                    versions.findVersion(memberId) shouldBe 0L
                }
            }
        }
    })
