@file:OptIn(ExperimentalUuidApi::class)

package com.arcalinki.link.service

import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.bookmarkimport.domain.ImportReversalTargets
import com.arcalinki.bookmarkimport.repository.BookmarkImportRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.domain.MemberRole
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.ImportFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.insertAiContext
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi

class GetLinkVersionServiceTest :
    BaseServiceTest({
        val users = koinGet<UserRepository>()
        val folders = koinGet<FolderRepository>()
        val members = koinGet<FolderMemberRepository>()
        val links = koinGet<LinkRepository>()
        val actions = koinGet<ActionRepository>()
        val imports = koinGet<BookmarkImportRepository>()
        val getVersion = koinGet<GetLinkVersionService>()
        val jobs = koinGet<AiJobRepository>()

        suspend fun version(userId: Long): String =
            getVersion
                .getLinkVersion(userId)
                .version

        suspend fun insertUser(): Long =
            users
                .insert(UserFixture.createRandomValidUser())
                .id!!

        suspend fun insertLink(
            ownerId: Long,
            folderId: Long? = null,
            status: LinkStatus = LinkStatus.C,
        ): Link =
            links.insert(
                LinkFixture.createRandomLinkOf(
                    ownerId = ownerId,
                    folderId = folderId,
                    thumbnailUrl = null,
                    sourceType = LinkFixture.randomRequestSourceType(),
                    status = status,
                ),
            )

        suspend fun insertAction(
            link: Link,
            isCompleted: Boolean = false,
        ): Long =
            actions
                .insert(
                    ActionFixture.createRandomActionOf(
                        linkId = link.id!!,
                        ownerId = link.ownerId,
                        reminderAt = null,
                        completedAt = if (isCompleted) RandomFixture.randomPastInstant() else null,
                    ),
                ).id!!

        fun linkWithUrl(
            link: Link,
            url: String = RandomFixture.randomUrl(),
        ): Link =
            link.update(
                folderId = link.folderId,
                url = url,
                title = link.title,
                summary = link.summary,
                memo = link.memo,
                tags = link.tags,
                thumbnailUrl = link.thumbnailUrl,
                sourceType = link.sourceType,
                previewPublicBaseUrl = RandomFixture.randomPreviewBaseUrl(),
                previewEnvironment = RandomFixture.randomPreviewEnvironment(),
            )

        suspend fun rename(folder: Folder) {
            folders.update(
                folder.update(
                    name = RandomFixture.randomSentenceWithMax(100),
                    emoji = RandomFixture.randomEmoji(),
                ),
            )
        }

        suspend fun setShared(
            folder: Folder,
            isShared: Boolean,
        ) {
            val sharedAt =
                Clock.System
                    .now()
                    .takeIf { isShared }
            folders.update(folder.update(name = folder.name, emoji = folder.emoji, sharedAt = sharedAt))
        }

        suspend fun setActionCompleted(
            actionId: Long,
            isCompleted: Boolean,
        ) {
            val action = actions.findById(actionId)!!
            actions.update(
                if (isCompleted) {
                    action.complete(
                        Clock.System
                            .now(),
                    )
                } else {
                    action.incomplete()
                },
            )
        }

        suspend fun insertBookmarkImport(ownerId: Long): Long {
            val importId =
                imports
                    .insert(
                        ImportFixture.createBookmarkImportOf(
                            ownerId = ownerId,
                            linkCount = 1,
                            folderCount = 1,
                            skippedCount = 0,
                        ),
                    ).id!!
            val folder =
                folders
                    .insertAll(listOf(FolderFixture.createImportedFolderOf(ownerId)))
                    .single()
            val link =
                links
                    .insertAll(
                        listOf(LinkFixture.createImportedLinkOf(ownerId = ownerId, folderId = folder.id)),
                    ).single()
            val importedFolder =
                imports
                    .insertFolders(
                        listOf(
                            ImportFixture.createImportFolderOf(
                                importId = importId,
                                folderId = folder.id!!,
                                name = folder.name,
                            ),
                        ),
                    ).single()
            imports.insertLinks(
                listOf(
                    ImportFixture.createImportLinkSnapshotOf(
                        importId = importId,
                        link = link,
                        importFolderId = importedFolder.id,
                    ),
                ),
            )
            return importId
        }

        suspend fun addMember(
            folder: Folder,
            userId: Long,
        ) {
            members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = userId))
        }

        Given("링크도 폴더도 없는 로그인 사용자") {
            var userId = 0L
            var otherId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                otherId = insertUser()
            }

            When("값을 두 번 조회하면") {
                Then("같은 64자리 SHA-256 값을 반환한다") {
                    val before = version(userId)
                    before shouldMatch Regex("[0-9a-f]{64}")
                    version(userId) shouldBe before
                }
            }

            When("관계없는 사용자가 링크를 저장하면") {
                val change =
                    suspend {
                        insertLink(ownerId = otherId)
                    }

                Then("버전이 그대로다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldBe before
                }
            }

            When("링크를 저장하면") {
                val change =
                    suspend {
                        insertLink(ownerId = userId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("폴더를 만들면") {
                val change =
                    suspend {
                        folders.insert(FolderFixture.createValidUnsharedFolder(userId))
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("북마크를 가져오면") {
                val change =
                    suspend {
                        insertBookmarkImport(userId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }
        }

        Given("개인 폴더와 링크를 가진 로그인 사용자") {
            var userId = 0L
            lateinit var folder: Folder
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                folder = folders.insert(FolderFixture.createValidUnsharedFolder(userId))
                link = insertLink(ownerId = userId, folderId = folder.id)
            }

            When("링크 주소를 바꾸면") {
                val change =
                    suspend {
                        links.update(linkWithUrl(link))
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("링크를 다른 개인 폴더로 옮기면") {
                lateinit var target: Folder
                beforeTest { target = folders.insert(FolderFixture.createValidUnsharedFolder(userId)) }

                val change =
                    suspend {
                        links.updatePatchFields(
                            linkId = link.id!!,
                            folderId = target.id,
                            title = link.title,
                            memo = link.memo,
                            tags = link.tags,
                            turnsPublicAt = null,
                        )
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    links
                        .findById(link.id!!)!!
                        .folderId shouldBe target.id
                    version(userId) shouldNotBe before
                }
            }

            When("AI 정리 결과가 링크를 다른 폴더로 옮기면") {
                lateinit var pendingLink: Link
                lateinit var target: Folder

                beforeTest {
                    target = folders.insert(FolderFixture.createValidUnsharedFolder(userId))
                    val (provider, model) = insertVersionAiContext(userId)
                    pendingLink =
                        insertLink(
                            ownerId = userId,
                            folderId = folder.id,
                            status = LinkStatus.G,
                        )
                    val job =
                        jobs.insert(
                            AiFixture.createPendingAiJobOf(
                                link = pendingLink,
                                userProviderId = provider.id!!,
                                modelId = model.id!!,
                            ),
                        )
                    pendingLink = links.update(pendingLink.copyAiStatus(status = LinkStatus.G, lastAiJobId = job.id))
                }

                val change =
                    suspend {
                        links.updateAiResult(
                            linkId = pendingLink.id!!,
                            folderId = target.id,
                            title = RandomFixture.randomSentenceWithMax(300),
                            summary = RandomFixture.randomSentenceWithMax(1000),
                            tags = pendingLink.tags,
                            status = LinkStatus.A,
                            lastAiJobId = pendingLink.lastAiJobId,
                            clearPublication = true,
                        )
                    }

                Then("폴더가 바뀌고 버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    links
                        .findById(pendingLink.id!!)!!
                        .folderId shouldBe target.id
                    version(userId) shouldNotBe before
                }
            }

            When("링크를 삭제하면") {
                val change =
                    suspend {
                        links.deleteById(link.id!!)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("폴더 이름과 이모지를 바꾸면") {
                val change =
                    suspend {
                        rename(folder)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("폴더를 링크와 함께 삭제하면") {
                val change =
                    suspend {
                        links.deleteAllByIds(listOf(link.id!!))
                        folders.deleteById(folder.id!!)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    links.findById(link.id!!) shouldBe null
                    version(userId) shouldNotBe before
                }
            }

            When("폴더를 삭제하고 링크를 미분류로 옮기면") {
                val change =
                    suspend {
                        links.assignFolderByIds(
                            linkIds = listOf(link.id!!),
                            folderId = null,
                            now =
                                Clock.System
                                    .now(),
                        )
                        folders.deleteById(folder.id!!)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    links
                        .findById(link.id!!)!!
                        .folderId shouldBe null
                    version(userId) shouldNotBe before
                }
            }

            When("링크에 액션을 추가하면") {
                val change =
                    suspend {
                        insertAction(link)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("액션을 완료하면") {
                var actionId = 0L
                beforeTest { actionId = insertAction(link) }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    setActionCompleted(actionId = actionId, isCompleted = true)
                    version(userId) shouldNotBe before
                }
            }

            When("완료한 액션을 되돌리면") {
                var actionId = 0L
                beforeTest { actionId = insertAction(link, isCompleted = true) }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    setActionCompleted(actionId = actionId, isCompleted = false)
                    version(userId) shouldNotBe before
                }
            }

            When("액션을 삭제하면") {
                var actionId = 0L
                beforeTest { actionId = insertAction(link) }

                val change = suspend { actions.deleteById(actionId) }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("액션을 다른 링크로 옮기면") {
                var actionId = 0L
                var targetId = 0L
                beforeTest {
                    actionId = insertAction(link)
                    targetId = insertLink(ownerId = userId).id!!
                }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    val action = actions.findById(actionId)!!
                    actions.update(
                        action.update(
                            linkId = targetId,
                            title = action.title,
                            reminderAt = null,
                            repeatUntil = null,
                            repeatDays = null,
                            repeatTime = null,
                            repeatTimezone = null,
                            now =
                                Clock.System
                                    .now(),
                        ),
                    )
                    version(userId) shouldNotBe before
                }
            }

            When("링크의 미리보기가 채워지면") {
                val change =
                    suspend {
                        links.updatePreview(
                            link.fillPreview(
                                thumbnailUrl = RandomFixture.randomPreviewUrl(),
                                faviconUrl = null,
                                isVideo = false,
                            ),
                        )
                    }

                Then("버전이 그대로다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    links
                        .findById(link.id!!)!!
                        .thumbnailUrl
                        .shouldNotBeNull()
                    version(userId) shouldBe before
                }
            }
        }

        Given("북마크 가져오기를 마친 로그인 사용자") {
            var userId = 0L
            var importId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                importId = insertBookmarkImport(userId)
            }

            When("가져온 링크와 폴더를 되돌리면") {
                val change =
                    suspend {
                        val bookmarkImport = imports.findById(importId)!!
                        val importedFolder =
                            imports
                                .findFoldersByImportId(importId)
                                .single()
                        val importedLink =
                            imports
                                .findLinksByImportId(importId)
                                .single()
                        val folderIds = listOf(importedFolder.folderId)
                        val linkIds = listOf(importedLink.linkId)
                        val now =
                            Clock.System
                                .now()
                        links.detachFolders(folderIds)
                        links.deleteAllByIds(linkIds)
                        folders.deleteAllByIds(folderIds)
                        imports.reverseLinks(importLinkIds = listOf(importedLink.id!!), reversedAt = now)
                        imports.reverseFolders(importFolderIds = listOf(importedFolder.id!!), reversedAt = now)
                        imports.update(
                            bookmarkImport.reverse(
                                targets = ImportReversalTargets(folderIds = folderIds, linkIds = linkIds),
                                now = now,
                            ),
                        )
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }
        }

        Given("다른 사용자가 소유한 공유 폴더의 멤버인 로그인 사용자") {
            var userId = 0L
            var otherMemberId = 0L
            lateinit var folder: Folder
            lateinit var link: Link
            var actionId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                otherMemberId = insertUser()
                folder = folders.insert(FolderFixture.createSharedFolderOf(insertUser()))
                members.insertIfAbsent(
                    FolderMemberFixture.createOwnerMember(folderId = folder.id!!, userId = folder.ownerId),
                )
                addMember(folder = folder, userId = userId)
                addMember(folder = folder, userId = otherMemberId)
                link = insertLink(ownerId = otherMemberId, folderId = folder.id)
                actionId = insertAction(link)
            }

            When("다른 멤버가 공유 폴더에 링크를 저장하면") {
                val change =
                    suspend {
                        insertLink(ownerId = otherMemberId, folderId = folder.id)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더의 자기 링크 주소를 바꾸면") {
                val change =
                    suspend {
                        links.update(linkWithUrl(link))
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 자기 링크를 공유 폴더 밖으로 옮기면") {
                val change =
                    suspend {
                        links.updatePatchFields(
                            linkId = link.id!!,
                            folderId = null,
                            title = link.title,
                            memo = link.memo,
                            tags = link.tags,
                            turnsPublicAt = null,
                        )
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더의 자기 링크를 삭제하면") {
                val change =
                    suspend {
                        links.deleteById(link.id!!)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더 링크에 액션을 추가하면") {
                val change =
                    suspend {
                        insertAction(link)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더 링크의 액션을 완료하면") {
                val change =
                    suspend {
                        setActionCompleted(actionId = actionId, isCompleted = true)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("다른 멤버가 공유 폴더 링크의 액션을 삭제하면") {
                val change =
                    suspend {
                        actions.deleteById(actionId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 폴더 이름을 바꾸면") {
                val change =
                    suspend {
                        rename(folder)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 공유를 끄면") {
                val change =
                    suspend {
                        setShared(folder = folder, isShared = false)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 폴더를 삭제하면") {
                val change =
                    suspend {
                        links.deleteAllByIds(listOf(link.id!!))
                        folders.deleteById(folder.id!!)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 사용자를 내보내면") {
                val change =
                    suspend {
                        members.deleteByFolderIdAndUserId(folderId = folder.id!!, userId = userId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("사용자가 스스로 나가면") {
                val change =
                    suspend {
                        members.deleteByFolderIdAndUserId(folderId = folder.id!!, userId = userId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 다른 멤버에게 소유권을 넘기면") {
                val change =
                    suspend {
                        folders.update(folder.delegateTo(otherMemberId))
                        members.updateRole(folderId = folder.id!!, userId = otherMemberId, role = MemberRole.OWNER)
                        members.deleteByFolderIdAndUserId(folderId = folder.id!!, userId = folder.ownerId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("소유자가 탈퇴하면") {
                val change =
                    suspend {
                        val successor =
                            members.findAllByFolderIdOrderByJoinedAtAsc(folder.id!!).first {
                                it.userId !=
                                    folder.ownerId
                            }
                        folders.update(folder.delegateTo(successor.userId))
                        members.updateRole(folderId = folder.id!!, userId = successor.userId, role = MemberRole.OWNER)
                        users.deleteById(folder.ownerId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("공유 폴더에 링크를 남긴 다른 멤버가 탈퇴하면") {
                val change =
                    suspend {
                        users.deleteById(otherMemberId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    links.findById(link.id!!) shouldBe null
                    version(userId) shouldNotBe before
                }
            }

            When("관계없는 사용자가 자기 링크와 액션을 바꾸면") {
                lateinit var unrelatedLink: Link
                var unrelatedActionId = 0L

                beforeTest {
                    unrelatedLink = insertLink(ownerId = insertUser())
                    unrelatedActionId = insertAction(unrelatedLink)
                }

                Then("버전이 그대로다") {
                    val before = version(userId)
                    links.update(linkWithUrl(unrelatedLink))
                    setActionCompleted(actionId = unrelatedActionId, isCompleted = true)
                    version(userId) shouldBe before
                }
            }
        }

        Given("공유 폴더에 초대받은 로그인 사용자") {
            var userId = 0L
            lateinit var folder: Folder

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                val ownerId = insertUser()
                folder = folders.insert(FolderFixture.createSharedFolderOf(ownerId))
                insertLink(ownerId = ownerId, folderId = folder.id)
            }

            When("초대를 수락하면") {
                val change =
                    suspend {
                        addMember(folder = folder, userId = userId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }
        }

        Given("공유 폴더를 나간 뒤 자기 링크를 남긴 로그인 사용자") {
            var userId = 0L
            lateinit var folder: Folder
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                folder = folders.insert(FolderFixture.createSharedFolderOf(insertUser()))
                addMember(folder = folder, userId = userId)
                link = insertLink(ownerId = userId, folderId = folder.id)
                members.deleteByFolderIdAndUserId(folderId = folder.id!!, userId = userId)
            }

            When("소유자가 그 폴더 이름을 바꾸면") {
                val change =
                    suspend {
                        rename(folder)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    version(userId) shouldNotBe before
                }
            }

            When("넘겨받을 멤버가 없는 소유자가 탈퇴해 폴더가 지워지면") {
                val change =
                    suspend {
                        folders.deleteById(folder.id!!)
                        users.deleteById(folder.ownerId)
                    }

                Then("버전이 달라진다") {
                    val before = version(userId)
                    shouldNotThrow<BusinessException> { change() }
                    folders.findById(folder.id!!) shouldBe null
                    links
                        .findById(link.id!!)!!
                        .folderId shouldBe null
                    version(userId) shouldNotBe before
                }
            }

            When("남은 멤버가 그 폴더에 링크를 저장하면") {
                var remainingMemberId = 0L

                beforeTest {
                    remainingMemberId = insertUser()
                    addMember(folder = folder, userId = remainingMemberId)
                }

                Then("버전이 그대로다") {
                    val before = version(userId)
                    insertLink(ownerId = remainingMemberId, folderId = folder.id)
                    version(userId) shouldBe before
                }
            }
        }

        Given("공유를 끈 폴더에 이전 멤버 행과 링크가 남아 있는 소유자") {
            var userId = 0L
            var formerMemberId = 0L
            lateinit var folder: Folder
            lateinit var link: Link

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = insertUser()
                formerMemberId = insertUser()
                folder = folders.insert(FolderFixture.createSharedFolderOf(userId))
                addMember(folder = folder, userId = formerMemberId)
                link = insertLink(ownerId = formerMemberId, folderId = folder.id)
                setShared(folder = folder, isShared = false)
            }

            When("이전 멤버가 폴더에 남긴 자기 링크의 주소를 바꾸면") {
                var jobId = 0L
                val url = RandomFixture.randomUrl()

                beforeTest {
                    val (provider, model) = insertVersionAiContext(formerMemberId)
                    jobId =
                        jobs
                            .insert(
                                AiFixture.createPendingAiJobOf(
                                    link = link,
                                    userProviderId = provider.id!!,
                                    modelId = model.id!!,
                                ),
                            ).id!!
                }

                Then("링크의 폴더는 유지되고 소유자의 버전이 그대로다") {
                    val before = version(userId)
                    links.update(
                        linkWithUrl(link = link, url = url).copyAiStatus(status = LinkStatus.G, lastAiJobId = jobId),
                    )
                    val updated = links.findById(link.id!!)!!
                    updated.folderId shouldBe folder.id
                    updated.url shouldBe url
                    version(userId) shouldBe before
                }
            }

            When("소유자가 공유를 다시 켜면") {
                val change =
                    suspend {
                        setShared(folder = folder, isShared = true)
                    }

                Then("버전이 달라진다") {
                    val before = version(formerMemberId)
                    shouldNotThrow<BusinessException> { change() }
                    version(formerMemberId) shouldNotBe before
                }
            }
        }

        Given("존재하지 않는 사용자") {
            When("값을 조회하면") {
                val read = suspend { version(RandomFixture.randomId()) }

                Then("사용자 없음 오류가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) { read() }
                }
            }
        }
    })

private suspend fun insertVersionAiContext(userId: Long) =
    insertAiContext(
        userId = userId,
        aiProviderRepository = koinGet<AiProviderRepository>(),
        availableModelRepository = koinGet<AvailableModelRepository>(),
        userProviderRepository = koinGet<UserProviderRepository>(),
    )
