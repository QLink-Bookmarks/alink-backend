package com.qlink.link.service

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.domain.Link
import com.qlink.link.dto.CopyLinkRequest
import com.qlink.link.dto.CreateLinkTodoRequest
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.FolderFixture
import com.qlink.support.fixture.FolderMemberFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.TodoFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.todo.repository.TodoRepository
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class LinkVersionServiceTest :
    BaseServiceTest({
        val versions = koinGet<LinkVersionRepository>()
        val users = koinGet<UserRepository>()
        val folders = koinGet<FolderRepository>()
        val members = koinGet<FolderMemberRepository>()
        val links = koinGet<LinkRepository>()
        val todos = koinGet<TodoRepository>()
        val getVersion = koinGet<GetLinkVersionService>()

        Given("버전이 아직 없는 사용자와 공유 폴더의 링크") {
            var ownerId = 0L
            var memberId = 0L
            var otherId = 0L
            var folderId = 0L
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = users.insert(UserFixture.createRandomValidUser()).id!!
                memberId = users.insert(UserFixture.createRandomValidUser()).id!!
                otherId = users.insert(UserFixture.createRandomValidUser()).id!!
                folderId = folders.insert(FolderFixture.createSharedFolderOf(ownerId)).id!!
                members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folderId, userId = memberId))
                link =
                    links.insert(
                        LinkFixture.createRandomLinkOf(
                            ownerId = ownerId,
                            folderId = folderId,
                            thumbnailUrl = null,
                            sourceType = LinkFixture.randomRequestSourceType(),
                        ),
                    )
            }

            When("변경 이력이 없는 사용자가 버전을 조회하면") {
                Then("0을 반환한다") {
                    getVersion.getLinkVersion(ownerId).version shouldBe 0L
                }
            }

            When("변경 이력이 생긴 사용자가 버전을 조회하면") {
                Then("저장된 버전을 반환하고 다른 사용자의 변경은 반영하지 않는다") {
                    versions.increase(listOf(ownerId))
                    val version = getVersion.getLinkVersion(ownerId).version
                    version shouldBe versions.findVersion(ownerId)
                    versions.increase(listOf(otherId))
                    getVersion.getLinkVersion(ownerId).version shouldBe version
                }
            }

            When("존재하지 않는 사용자가 버전을 조회하면") {
                val read = suspend { getVersion.getLinkVersion(RandomFixture.randomId()) }
                Then("사용자 없음 오류가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) { read() }
                }
            }

            When("미분류 링크를 생성하면") {
                Then("저장한 사용자의 버전이 오른다") {
                    koinGet<CreateLinkService>().createLink(ownerId, LinkFixture.createValidLinkRequest())
                    versions.findVersion(ownerId) shouldBe 1L
                }
            }

            When("공유 폴더에서 멤버가 링크를 생성하면") {
                Then("폴더 소유자와 멤버의 버전이 오르고 다른 사용자의 버전은 유지된다") {
                    koinGet<CreateLinkService>().createLink(memberId, LinkFixture.createValidLinkRequest(folderId = folderId))
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                    versions.findVersion(otherId) shouldBe 0L
                }
            }

            When("액션을 포함한 링크를 생성하면") {
                Then("저장한 사용자의 버전이 한 번 오른다") {
                    val request =
                        LinkFixture.createValidLinkRequest(
                            todos = listOf(CreateLinkTodoRequest(title = RandomFixture.randomSentenceWithMax(50))),
                        )
                    koinGet<CreateLinkService>().createLink(ownerId, request)
                    versions.findVersion(ownerId) shouldBe 1L
                }
            }

            When("이전 멤버 행이 남은 비공유 폴더에 링크를 생성하면") {
                Then("폴더 소유자만 버전이 오른다") {
                    val folder = folders.findById(folderId)!!
                    folders.update(folder.update(name = folder.name, emoji = folder.emoji, sharedAt = null))
                    koinGet<CreateLinkService>().createLink(ownerId, LinkFixture.createValidLinkRequest(folderId = folderId))
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 0L
                }
            }

            When("공유 폴더의 링크를 내 폴더로 복사하면") {
                Then("복사한 멤버의 버전이 오른다") {
                    val target = folders.insert(FolderFixture.createValidUnsharedFolder(memberId))
                    val request = CopyLinkRequest(fromFolderId = folderId, toFolderId = target.id)
                    koinGet<CopyLinkService>().copyLink(memberId, link.id!!, request)
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("공유 폴더에 있는 링크의 주소를 변경하면") {
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = LinkFixture.createUpdateLinkRequestFrom(link).copy(url = RandomFixture.randomUrl())
                    koinGet<UpdateLinkService>().updateLink(ownerId, link.id!!, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("다른 개인 폴더로 링크를 수정하면") {
                Then("소유자와 이전 멤버의 버전이 오른다") {
                    val target = folders.insert(FolderFixture.createValidUnsharedFolder(ownerId))
                    val request = LinkFixture.createUpdateLinkRequestFrom(link).copy(folderId = target.id)
                    koinGet<UpdateLinkService>().updateLink(ownerId, link.id!!, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("링크의 제목만 수정하면") {
                Then("소유자와 멤버의 버전이 유지된다") {
                    val request = LinkFixture.createUpdateLinkRequestFrom(link).copy(title = RandomFixture.randomSentenceWithMax(100))
                    koinGet<UpdateLinkService>().updateLink(ownerId, link.id!!, request)
                    versions.findVersion(ownerId) shouldBe 0L
                    versions.findVersion(memberId) shouldBe 0L
                }
            }

            When("부분 수정으로 다른 공유 폴더로 이동하면") {
                Then("이전 폴더와 새 폴더의 멤버 버전이 오른다") {
                    val target = folders.insert(FolderFixture.createSharedFolderOf(ownerId))
                    members.insertIfAbsent(FolderMemberFixture.createMember(folderId = target.id!!, userId = otherId))
                    koinGet<PatchLinkService>().patchLink(ownerId, link.id!!, LinkFixture.createPatchLinkRequest(folderId = target.id))
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                    versions.findVersion(otherId) shouldBe 1L
                }
            }

            When("부분 수정으로 액션을 추가하면") {
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = LinkFixture.createPatchLinkRequest(todos = listOf(LinkFixture.createPatchLinkTodoRequest()))
                    koinGet<PatchLinkService>().patchLink(ownerId, link.id!!, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("부분 수정으로 액션을 삭제하면") {
                beforeTest {
                    todos.insert(TodoFixture.createRandomTodoOf(linkId = link.id!!, ownerId = ownerId))
                }
                Then("소유자와 멤버의 버전이 오른다") {
                    val request = LinkFixture.createPatchLinkRequest(todos = emptyList())
                    koinGet<PatchLinkService>().patchLink(ownerId, link.id!!, request)
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                }
            }

            When("부분 수정으로 메모와 태그만 바꾸면") {
                Then("소유자와 멤버의 버전이 유지된다") {
                    val request =
                        LinkFixture.createPatchLinkRequest(
                            memo = RandomFixture.randomSentenceWithMax(100),
                            tags = listOf(RandomFixture.randomSentenceWithMax(10)),
                        )
                    koinGet<PatchLinkService>().patchLink(ownerId, link.id!!, request)
                    versions.findVersion(ownerId) shouldBe 0L
                    versions.findVersion(memberId) shouldBe 0L
                }
            }

            When("공유 폴더의 링크를 삭제하면") {
                val delete = suspend { koinGet<DeleteLinkService>().deleteLink(ownerId, link.id!!) }
                Then("소유자와 멤버의 버전이 오르고 다른 사용자의 버전은 유지된다") {
                    shouldNotThrow<BusinessException> { delete() }
                    versions.findVersion(ownerId) shouldBe 1L
                    versions.findVersion(memberId) shouldBe 1L
                    versions.findVersion(otherId) shouldBe 0L
                }
            }

            When("즐겨찾기만 바꾸면") {
                val setFavorite = suspend { koinGet<SetLinkFavoriteService>().setFavorite(ownerId, link.id!!, true) }
                Then("소유자의 버전이 유지된다") {
                    shouldNotThrow<BusinessException> { setFavorite() }
                    versions.findVersion(ownerId) shouldBe 0L
                }
            }
        }
    })
