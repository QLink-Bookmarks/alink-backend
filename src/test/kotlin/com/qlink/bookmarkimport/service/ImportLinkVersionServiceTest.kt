@file:OptIn(ExperimentalUuidApi::class)

package com.qlink.bookmarkimport.service

import com.qlink.bookmarkimport.repository.BookmarkImportRepository
import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.FolderMemberFixture
import com.qlink.support.fixture.ImportRequestFixture
import com.qlink.support.fixture.LinkFixture
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import kotlin.uuid.ExperimentalUuidApi

class ImportLinkVersionServiceTest :
    BaseServiceTest({
        val versions = koinGet<LinkVersionRepository>()
        val users = koinGet<UserRepository>()
        val folders = koinGet<FolderRepository>()
        val members = koinGet<FolderMemberRepository>()
        val links = koinGet<LinkRepository>()
        val imports = koinGet<BookmarkImportRepository>()
        val createImport = koinGet<CreateImportService>()
        val reverse = koinGet<CreateImportReversalService>()

        Given("북마크를 가져오는 로그인 사용자") {
            var ownerId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = users.insert(UserFixture.createRandomValidUser()).id!!
            }

            When("새 링크를 가져오면") {
                Then("사용자의 버전이 오른다") {
                    createImport.createImport(ownerId, ImportRequestFixture.createImportRequest())
                    versions.findVersion(ownerId) shouldBe 1L
                }
            }

            When("가져올 링크가 모두 이미 저장된 주소이면") {
                val url = RandomFixture.randomUrl()
                beforeTest {
                    links.insert(LinkFixture.createRandomLinkOf(ownerId = ownerId, url = url))
                }

                val importDuplicate =
                    suspend {
                        val request =
                            ImportRequestFixture.createImportRequest(
                                links = listOf(ImportRequestFixture.createLinkRequest(url = url)),
                            )
                        createImport.createImport(ownerId, request)
                    }
                Then("저장할 링크가 없다는 오류가 발생하고 버전이 유지된다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.IMPORT_NOTHING_TO_IMPORT.message) { importDuplicate() }
                    versions.findVersion(ownerId) shouldBe 0L
                }
            }
        }

        Given("폴더 한 개와 그 안의 링크를 가져온 사용자") {
            var ownerId = 0L
            var importId = 0L
            var folderId = 0L
            var linkId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                ownerId = users.insert(UserFixture.createRandomValidUser()).id!!
                val folder = ImportRequestFixture.createFolderRequest()
                val request =
                    ImportRequestFixture.createImportRequest(
                        folders = listOf(folder),
                        links = listOf(ImportRequestFixture.createLinkRequest(folderKey = folder.key)),
                    )
                importId = createImport.createImport(ownerId, request).id
                folderId = imports.findFoldersByImportId(importId).single().folderId
                linkId = imports.findLinksByImportId(importId).single().linkId
            }

            When("가져온 링크와 폴더를 되돌리면") {
                Then("사용자의 버전이 다시 오른다") {
                    val version = versions.findVersion(ownerId)
                    val request = ImportRequestFixture.createReversalRequest(linkIds = listOf(linkId), folderIds = listOf(folderId))
                    reverse.createReversal(ownerId, importId, request)
                    versions.findVersion(ownerId) shouldBe version + 1L
                }
            }

            When("가져온 폴더를 공유한 뒤 되돌리면") {
                var memberId = 0L
                beforeTest {
                    memberId = users.insert(UserFixture.createRandomValidUser()).id!!
                    val folder = folders.findById(folderId)!!
                    folders.update(folder.update(name = folder.name, emoji = folder.emoji, sharedAt = RandomFixture.randomPastInstant()))
                    members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folderId, userId = memberId))
                }

                Then("폴더 멤버의 버전도 오른다") {
                    val request = ImportRequestFixture.createReversalRequest(linkIds = listOf(linkId))
                    reverse.createReversal(ownerId, importId, request)
                    versions.findVersion(memberId) shouldBe 1L
                }
            }
        }
    })
