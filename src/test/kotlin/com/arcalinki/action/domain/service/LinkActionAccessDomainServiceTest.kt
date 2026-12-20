package com.arcalinki.action.domain.service

import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class LinkActionAccessDomainServiceTest :
    BehaviorSpec({
        Given("폴더 없는 링크") {
            val ownerId = RandomFixture.randomId()
            val link = LinkFixture.createRandomLinkOf(ownerId = ownerId)

            When("링크 주인이 액션을 조회하면") {
                Then("읽을 수 있다") {
                    LinkActionAccessDomainService.isReadable(
                        link,
                        folder = null,
                        isFolderMember = false,
                        userId = ownerId,
                    ) shouldBe
                        true
                }
            }

            When("링크 주인이 아닌 사용자가 액션을 조회하면") {
                val userId = RandomFixture.randomId()

                Then("읽을 수 없다") {
                    LinkActionAccessDomainService.isReadable(
                        link,
                        folder = null,
                        isFolderMember = false,
                        userId = userId,
                    ) shouldBe
                        false
                }
            }
        }

        Given("공유 폴더에 있는 다른 사용자의 링크") {
            val ownerId = RandomFixture.randomId()
            val folder = FolderFixture.createSharedFolderOf(ownerId)
            val link = LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = folder.id)
            val userId = RandomFixture.randomId()

            When("공유 폴더의 멤버가 액션을 조회하면") {
                Then("읽을 수 있다") {
                    LinkActionAccessDomainService.isReadable(
                        link,
                        folder,
                        isFolderMember = true,
                        userId = userId,
                    ) shouldBe
                        true
                }
            }

            When("공유 폴더의 멤버가 아닌 사용자가 액션을 조회하면") {
                Then("읽을 수 없다") {
                    LinkActionAccessDomainService.isReadable(
                        link,
                        folder,
                        isFolderMember = false,
                        userId = userId,
                    ) shouldBe
                        false
                }
            }
        }

        Given("공유하지 않은 폴더에 있는 다른 사용자의 링크") {
            val ownerId = RandomFixture.randomId()
            val folder = FolderFixture.createValidUnsharedFolder(ownerId)
            val link = LinkFixture.createRandomLinkOf(ownerId = ownerId, folderId = folder.id)
            val userId = RandomFixture.randomId()

            When("폴더의 멤버 행이 있는 사용자가 액션을 조회하면") {
                Then("읽을 수 없다") {
                    LinkActionAccessDomainService.isReadable(
                        link,
                        folder,
                        isFolderMember = true,
                        userId = userId,
                    ) shouldBe
                        false
                }
            }
        }
    })
