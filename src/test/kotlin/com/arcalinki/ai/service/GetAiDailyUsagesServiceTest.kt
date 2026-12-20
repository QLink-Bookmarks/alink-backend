package com.arcalinki.ai.service

import com.arcalinki.ai.domain.AiProviderType
import com.arcalinki.ai.domain.AvailableModel
import com.arcalinki.ai.domain.DailyUsage
import com.arcalinki.ai.domain.UserProvider
import com.arcalinki.ai.dto.AiDailyUsageDayItemResponse
import com.arcalinki.ai.dto.AiDailyUsageDayResponse
import com.arcalinki.ai.dto.AiDailyUsageModelResponse
import com.arcalinki.ai.dto.AiDailyUsagesResponse
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.DailyUsageRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.AiFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.copyForTestRole
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.core.test.TestType
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.time.Instant
import kotlin.time.toJavaInstant

class GetAiDailyUsagesServiceTest :
    BaseServiceTest({
        val service = koinGet<GetAiDailyUsagesService>()
        val users = koinGet<UserRepository>()
        val providers = koinGet<AiProviderRepository>()
        val models = koinGet<AvailableModelRepository>()
        val keys = koinGet<UserProviderRepository>()
        val usages = koinGet<DailyUsageRepository>()

        Given("공용 키와 개인 키 사용량이 여러 날짜와 모델에 걸쳐 있는 제공자들") {
            var adminId = 0L
            lateinit var firstModel: AvailableModel
            lateinit var inactiveModel: AvailableModel
            lateinit var secondProviderModel: AvailableModel
            lateinit var firstSharedKey: UserProvider
            lateinit var startDate: LocalDate
            lateinit var endDate: LocalDate
            lateinit var sharedUsages: List<DailyUsage>

            suspend fun insertUsage(
                key: UserProvider,
                model: AvailableModel,
                date: LocalDate,
            ): DailyUsage =
                usages.insert(
                    AiFixture.createDailyUsageOf(userProviderId = key.id!!, modelId = model.id!!, usageDate = date),
                )

            suspend fun persistedUsage(usage: DailyUsage): DailyUsage =
                usages.findByUserIdAndProviderIdAndUsageDate(
                    userProviderId = usage.userProviderId,
                    modelId = usage.modelId,
                    usageDate = usage.usageDate,
                )!!

            suspend fun query(
                start: LocalDate = startDate,
                end: LocalDate = endDate,
            ) = service.getAiDailyUsages(loginId = adminId, startDate = start.toString(), endDate = end.toString())

            beforeTest {
                if (it.type != TestType.Test) {
                    return@beforeTest
                }
                adminId =
                    users
                        .insert(
                            UserFixture
                                .createRandomValidUser()
                                .copyForTestRole(role = Role.ADMIN),
                        ).id!!
                val sharedOwnerId =
                    users
                        .insert(UserFixture.createRandomValidSuperAdmin())
                        .id!!
                val personalOwner = users.insert(UserFixture.createRandomValidUser())
                val (firstType, secondType) =
                    AiProviderType.entries
                        .shuffled()
                val firstProviderId =
                    providers
                        .insert(AiFixture.createRandomValidAiProvider(type = firstType))
                        .id!!
                val secondProviderId =
                    providers
                        .insert(AiFixture.createRandomValidAiProvider(type = secondType))
                        .id!!
                secondProviderModel =
                    models.insert(AiFixture.createRandomAvailableModelOf(providerId = secondProviderId))
                firstModel = models.insert(AiFixture.createRandomAvailableModelOf(providerId = firstProviderId))
                inactiveModel =
                    models.insert(
                        AiFixture.createRandomAvailableModelOf(providerId = firstProviderId, isActive = false),
                    )
                val personalOnlyModel =
                    models.insert(
                        AiFixture.createRandomAvailableModelOf(providerId = firstProviderId),
                    )
                firstSharedKey =
                    keys.insert(
                        AiFixture.createSharedUserProviderOf(userId = sharedOwnerId, providerId = firstProviderId),
                    )
                val secondSharedKey =
                    keys.insert(
                        AiFixture.createSharedUserProviderOf(userId = sharedOwnerId, providerId = secondProviderId),
                    )
                val personalKey =
                    keys.insert(
                        AiFixture.createUserProviderOf(userId = personalOwner.id!!, providerId = firstProviderId),
                    )

                startDate =
                    RandomFixture
                        .randomDateTime()
                        .toLocalDate()
                endDate = startDate.plusDays(RandomFixture.randomLong(2, 30))
                sharedUsages =
                    listOf(
                        insertUsage(key = secondSharedKey, model = secondProviderModel, date = endDate),
                        insertUsage(key = firstSharedKey, model = inactiveModel, date = endDate),
                        insertUsage(key = firstSharedKey, model = firstModel, date = endDate),
                        insertUsage(key = secondSharedKey, model = secondProviderModel, date = startDate),
                    )
                insertUsage(key = firstSharedKey, model = firstModel, date = startDate.minusDays(1))
                insertUsage(key = firstSharedKey, model = firstModel, date = endDate.plusDays(1))
                insertUsage(key = personalKey, model = firstModel, date = endDate)
                insertUsage(key = personalKey, model = personalOnlyModel, date = startDate)
            }

            When("여러 날짜와 모델의 사용량이 있는 구간을 조회하면") {
                Then("구간 안 공용 키의 요청 수와 토큰 수만 반환한다") {
                    val expected =
                        sharedUsages
                            .map { persistedUsage(it) }
                            .groupBy {
                                it.usageDate
                                    .toString()
                            }.mapValues { (_, rows) ->
                                rows.associate {
                                    it.modelId to (
                                        it.requests
                                            .toLong() to
                                            it.tokens
                                                .toLong()
                                    )
                                }
                            }
                    val result = query()

                    result.days.associate { day ->
                        day.date to
                            day.items
                                .associate { it.modelId to (it.requests to it.tokens) }
                    } shouldBe expected
                }
            }

            When("날짜와 모델의 기록이 정렬과 다른 순서로 저장되어 있으면") {
                Then("날짜는 오름차순이고 모델 목록과 각 날짜의 항목은 제공자 ID와 모델 ID 오름차순이다") {
                    val result = query()
                    val orderedModelIds = listOf(firstModel.id, inactiveModel.id, secondProviderModel.id)

                    result.days
                        .map { it.date } shouldBe listOf(startDate.toString(), endDate.toString())
                    result.models
                        .map { it.modelId } shouldBe orderedModelIds
                    result.days
                        .last()
                        .items
                        .map { it.modelId } shouldBe orderedModelIds
                }
            }

            When("조회 기간에 사용한 모델과 개인 키로만 사용한 모델이 있으면") {
                Then("모델 목록에는 공용 키로 사용한 모델의 제공자 종류와 모델 이름이 담긴다") {
                    val expected =
                        listOf(firstModel, inactiveModel, secondProviderModel).map {
                            val model = models.findById(it.id!!)!!
                            val provider = providers.findById(model.providerId)!!
                            AiDailyUsageModelResponse(
                                providerId = provider.id!!,
                                providerType = provider.type,
                                modelId = model.id!!,
                                model = model.model,
                            )
                        }

                    query().models shouldBe expected
                }
            }

            When("시작일 전날과 시작일, 종료일과 종료일 다음 날에 사용량이 있으면") {
                Then("시작일과 종료일만 포함한다") {
                    val result = query()

                    result.startDate shouldBe startDate.toString()
                    result.endDate shouldBe endDate.toString()
                    result.days
                        .map { it.date } shouldBe listOf(startDate.toString(), endDate.toString())
                }
            }

            When("윤일과 다음 날의 UTC 자정 경계에 사용량이 있으면") {
                lateinit var boundaryUsages: List<DailyUsage>

                beforeTest {
                    if (it.type != TestType.Test) {
                        return@beforeTest
                    }
                    boundaryUsages =
                        listOf(
                            Instant.parse("2028-02-29T23:59:59.999999Z"),
                            Instant.parse("2028-03-01T00:00:00Z"),
                        ).map {
                            val date =
                                it
                                    .toJavaInstant()
                                    .atOffset(ZoneOffset.UTC)
                                    .toLocalDate()
                            insertUsage(key = firstSharedKey, model = firstModel, date = date)
                        }
                }

                Then("두 UTC 날짜의 사용량을 각각 집계한다") {
                    val expected =
                        boundaryUsages.map { persistedUsage(it) }.map {
                            AiDailyUsageDayResponse(
                                date =
                                    it.usageDate
                                        .toString(),
                                items =
                                    listOf(
                                        AiDailyUsageDayItemResponse(
                                            modelId = it.modelId,
                                            requests =
                                                it.requests
                                                    .toLong(),
                                            tokens =
                                                it.tokens
                                                    .toLong(),
                                        ),
                                    ),
                            )
                        }

                    query(
                        start =
                            boundaryUsages
                                .first()
                                .usageDate,
                        end =
                            boundaryUsages
                                .last()
                                .usageDate,
                    ).days shouldBe
                        expected
                }
            }

            When("기간 안에 사용량이 없는 날짜와 그날 쓰지 않은 모델이 있으면") {
                Then("빈 날짜와 사용하지 않은 모델의 항목은 빠진다") {
                    val result = query()

                    result.days
                        .none {
                            it.date ==
                                startDate
                                    .plusDays(1)
                                    .toString()
                        } shouldBe true
                    result.days
                        .first()
                        .items
                        .map { it.modelId } shouldBe listOf(secondProviderModel.id)
                }
            }

            When("사용량이 없는 구간을 조회하면") {
                Then("요청한 양 끝 날짜와 빈 모델 목록, 빈 날짜 목록을 반환한다") {
                    val emptyStart = endDate.plusDays(2)
                    val emptyEnd = emptyStart.plusDays(RandomFixture.randomLong(1, 30))
                    val result = query(start = emptyStart, end = emptyEnd)

                    result.startDate shouldBe emptyStart.toString()
                    result.endDate shouldBe emptyEnd.toString()
                    result.models shouldBe emptyList()
                    result.days shouldBe emptyList()
                }
            }

            When("비활성 모델에 기간 안 사용량이 있으면") {
                Then("비활성 모델도 모델 목록과 날짜 항목에 담긴다") {
                    val model = models.findById(inactiveModel.id!!)!!
                    val result = query()

                    model.activeAt shouldBe null
                    result.models
                        .single { it.modelId == model.id }
                        .model shouldBe model.model
                    result.days
                        .last()
                        .items
                        .any { it.modelId == model.id } shouldBe true
                }
            }

            When("같은 날 같은 모델에 공용 키 행이 둘 이상이면") {
                lateinit var modelUsages: List<DailyUsage>

                beforeTest {
                    if (it.type != TestType.Test) {
                        return@beforeTest
                    }
                    val owners = List(2) { users.insert(UserFixture.createRandomValidSuperAdmin()) }
                    modelUsages =
                        owners.map { owner ->
                            val key =
                                keys.insert(
                                    AiFixture.createSharedUserProviderOf(
                                        userId = owner.id!!,
                                        providerId = firstModel.providerId,
                                    ),
                                )
                            usages.insert(
                                AiFixture.createDailyUsageOf(
                                    userProviderId = key.id!!,
                                    modelId = firstModel.id!!,
                                    usageDate = startDate,
                                    tokens = Int.MAX_VALUE - RandomFixture.randomInt(1, 100),
                                ),
                            )
                        }
                }

                Then("요청 수와 토큰 수가 모델 항목 하나로 합산된다") {
                    val expected = modelUsages.map { persistedUsage(it) }
                    val item =
                        query()
                            .days
                            .first()
                            .items
                            .single { it.modelId == firstModel.id }

                    item.requests shouldBe
                        expected.sumOf {
                            it.requests
                                .toLong()
                        }
                    item.tokens shouldBe
                        expected.sumOf {
                            it.tokens
                                .toLong()
                        }
                }
            }

            When("시작일이나 종료일이 비어 있거나 존재하지 않는 날짜이면") {
                val getAiDailyUsages: suspend (String?, String?) -> AiDailyUsagesResponse =
                    { start, end -> service.getAiDailyUsages(loginId = adminId, startDate = start, endDate = end) }

                Then("잘못된 요청 오류를 던진다") {
                    listOf(null, "", "2026-2-3", "2026-02-30").forEach { invalidDate ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_BAD_REQUEST.message) {
                            getAiDailyUsages(invalidDate, endDate.toString())
                        }
                        shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_BAD_REQUEST.message) {
                            getAiDailyUsages(startDate.toString(), invalidDate)
                        }
                    }
                }
            }
        }
    })
