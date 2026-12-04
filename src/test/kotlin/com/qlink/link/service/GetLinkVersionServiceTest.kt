package com.qlink.link.service

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import com.qlink.link.repository.LinkVersionRepository
import com.qlink.support.BaseServiceTest
import com.qlink.support.fixture.RandomFixture
import com.qlink.support.fixture.UserFixture
import com.qlink.support.koinGet
import com.qlink.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe

class GetLinkVersionServiceTest :
    BaseServiceTest({
        val versions = koinGet<LinkVersionRepository>()
        val users = koinGet<UserRepository>()
        val service = koinGet<GetLinkVersionService>()

        Given("아직 변경이 없는 사용자") {
            var userId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = users.insert(UserFixture.createRandomValidUser()).id!!
            }

            When("사용자가 버전을 조회하면") {
                Then("0을 반환한다") {
                    service.getLinkVersion(userId).version shouldBe 0L
                }
            }
        }

        Given("변경으로 버전이 오른 사용자") {
            var userId = 0L

            beforeTest {
                if (it.type != TestType.Test) return@beforeTest
                userId = users.insert(UserFixture.createRandomValidUser()).id!!
                versions.increase(listOf(userId))
            }

            When("사용자가 버전을 조회하면") {
                Then("저장된 버전을 반환한다") {
                    service.getLinkVersion(userId).version shouldBe versions.findVersion(userId)
                }
            }

            When("다른 사용자의 버전이 오른 뒤 조회하면") {
                Then("자신의 버전은 그대로다") {
                    val otherId = users.insert(UserFixture.createRandomValidUser()).id!!
                    val previous = service.getLinkVersion(userId).version
                    versions.increase(listOf(otherId))

                    service.getLinkVersion(userId).version shouldBe previous
                }
            }
        }

        Given("존재하지 않는 사용자") {
            When("사용자가 버전을 조회하면") {
                val read = suspend { service.getLinkVersion(RandomFixture.randomId()) }

                Then("사용자 없음 오류가 발생한다") {
                    shouldThrowWithMessage<BusinessException>(ErrorCode.LINK_OWNER_NOT_FOUND.message) { read() }
                }
            }
        }
    })
