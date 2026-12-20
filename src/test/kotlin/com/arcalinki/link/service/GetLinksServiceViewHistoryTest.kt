package com.arcalinki.link.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.scroll.Base64CursorCodec
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.common.search.SortDirection
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.domain.Link
import com.arcalinki.link.domain.LinkOrderKey
import com.arcalinki.link.domain.LinkSort
import com.arcalinki.link.domain.LinkTimeWindowPolicy
import com.arcalinki.link.domain.MIN_FREQUENT_VIEW_COUNT
import com.arcalinki.link.domain.SearchKeyword
import com.arcalinki.link.dto.LinkListFiltersQuery
import com.arcalinki.link.dto.LinkSearchCursor
import com.arcalinki.link.dto.LinkSearchCursorValue
import com.arcalinki.link.dto.LinkViewFiltersQuery
import com.arcalinki.link.dto.SearchLinksQuery
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.repository.LinkViewRepository
import com.arcalinki.support.BaseServiceTest
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.LinkViewFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.withPublication
import com.arcalinki.support.koinGet
import com.arcalinki.support.truncatedToSecond
import com.arcalinki.user.repository.UserRepository
import io.kotest.assertions.throwables.shouldThrowWithMessage
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class GetLinksServiceViewHistoryTest :
    BaseServiceTest({
        val users = koinGet<UserRepository>()
        val folders = koinGet<FolderRepository>()
        val members = koinGet<FolderMemberRepository>()
        val links = koinGet<LinkRepository>()
        val views = koinGet<LinkViewRepository>()
        val now =
            Clock.System
                .now()
                .truncatedToSecond()!!
        val fixedTimeRepository =
            object : LinkRepository by links {
                private val fixedPolicy = LinkTimeWindowPolicy(now)

                override suspend fun search(
                    ownerId: Long,
                    keyword: SearchKeyword?,
                    folderId: Long?,
                    isFavorite: Boolean?,
                    sort: LinkSort,
                    cursor: LinkSearchCursor?,
                    size: Int,
                    recentSince: Instant?,
                    frequentViewSince: Instant,
                    minFrequentViewCount: Long,
                    forgottenSavedAtOrBefore: Instant,
                    forgottenViewedAtOrBefore: Instant,
                    viewFilters: LinkViewFiltersQuery,
                    isPublic: Boolean?,
                    linkId: Long?,
                    listFilters: LinkListFiltersQuery,
                ): List<SearchLinksQuery> =
                    links.search(
                        ownerId = ownerId,
                        keyword = keyword,
                        folderId = folderId,
                        isFavorite = isFavorite,
                        sort = sort,
                        cursor = cursor,
                        size = size,
                        recentSince =
                            fixedPolicy
                                .recentSince()
                                .takeIf { recentSince != null },
                        frequentViewSince = fixedPolicy.frequentViewSince(),
                        minFrequentViewCount = MIN_FREQUENT_VIEW_COUNT,
                        forgottenSavedAtOrBefore = fixedPolicy.forgottenSavedAtOrBefore(),
                        forgottenViewedAtOrBefore = fixedPolicy.forgottenViewedAtOrBefore(),
                        viewFilters = viewFilters,
                        isPublic = isPublic,
                        linkId = linkId,
                        listFilters = listFilters,
                    )
            }
        val application =
            koinApplication {
                modules(
                    module {
                        single {
                            GetLinksService(
                                tx = koinGet(),
                                linkRepository = fixedTimeRepository,
                                actionRepository = koinGet(),
                                userRepository = users,
                                folderAccessValidator = koinGet(),
                            )
                        }
                    },
                )
            }
        val service = koinGet<GetLinksService>(application.koin)
        afterSpec { application.close() }

        suspend fun insertUser() =
            users
                .insert(UserFixture.createRandomValidUser())
                .id!!

        suspend fun insertLink(
            ownerId: Long,
            createdAt: Instant = now - 30.days,
            folderId: Long? = null,
            excludedAt: Instant? = null,
            favoriteAt: Instant? = null,
        ) = links.insert(
            LinkFixture.createRandomLinkOf(
                ownerId = ownerId,
                createdAt = createdAt,
                folderId = folderId,
                forgottenExcludedAt = excludedAt,
                favoriteAt = favoriteAt,
            ),
        )

        suspend fun recordViews(
            link: Link,
            viewer: Long,
            vararg times: Instant,
        ) {
            times.forEach {
                views.insert(
                    LinkViewFixture.createViewOf(linkId = link.id!!, userId = viewer, viewedAt = it),
                )
            }
        }

        suspend fun listLinks(
            viewerId: Long,
            isFrequent: Boolean? = null,
            isForgotten: Boolean? = null,
            orderKey: String? = null,
            order: String? = null,
            size: Int = 15,
            cursor: String? = null,
            isFavorite: Boolean? = null,
            query: String? = null,
            folderId: Long? = null,
        ) = service.getMemberLinksOrNull(
            viewerId = viewerId,
            query = query,
            folderId = folderId,
            isFavorite = isFavorite,
            orderKey = orderKey,
            order = order,
            scrollRequest = ScrollRequest(cursor = cursor, size = size),
            isFrequent = isFrequent,
            isForgotten = isForgotten,
        )!!

        Given("최근 14일에 4·3·2번 연 링크와 오래전에만 연 링크, 연 적 없는 링크") {
            var owner = 0L
            lateinit var fourViews: Link
            lateinit var threeViews: Link
            lateinit var twoViews: Link
            lateinit var oldViews: Link
            lateinit var noViews: Link

            beforeTest {
                owner = insertUser()
                fourViews = insertLink(owner)
                threeViews = insertLink(owner)
                twoViews = insertLink(owner)
                oldViews = insertLink(owner)
                noViews = insertLink(owner)
                recordViews(fourViews, owner, now - 2.days, now - 3.days, now - 4.days, now - 5.days)
                recordViews(threeViews, owner, now - 3.days, now - 4.days, now - 5.days)
                recordViews(twoViews, owner, now - 4.days, now - 5.days)
                recordViews(oldViews, owner, now - 15.days, now - 16.days, now - 17.days)
            }

            When("열람 필터 없이 조회하면") {
                Then("링크마다 최근 열람 수와 마지막 열람 시각을 반환한다") {
                    val expectedCounts =
                        mapOf(
                            fourViews.id to 4,
                            threeViews.id to 3,
                            twoViews.id to 2,
                            oldViews.id to 0,
                            noViews.id to 0,
                        )
                    val page = listLinks(owner).contents
                    page.associate { it.id to it.recentViewCount } shouldBe expectedCounts
                    page.forEach { link ->
                        link.lastViewedAt shouldBe
                            views
                                .findAllByLinkId(link.id)
                                .maxOfOrNull { it.viewedAt }
                    }
                }
            }

            When("자주 찾는 링크를 조회하면") {
                Then("최근에 3번 이상 연 링크만 나온다") {
                    listLinks(owner, isFrequent = true)
                        .contents
                        .map { it.id }
                        .toSet() shouldBe
                        setOf(fourViews.id, threeViews.id)
                }
            }

            When("자주 찾는 링크를 제외하고 조회하면") {
                Then("적게 열었거나 오래전에 열었거나 연 적 없는 링크가 나온다") {
                    listLinks(owner, isFrequent = false)
                        .contents
                        .map { it.id }
                        .toSet() shouldBe
                        setOf(twoViews.id, oldViews.id, noViews.id)
                }
            }

            When("자주 찾는 링크를 최근 열람 수로 정렬하면") {
                Then("더 많이 연 링크가 앞에 나온다") {
                    listLinks(owner, isFrequent = true, orderKey = "recent_view_count")
                        .contents
                        .map { it.id } shouldBe
                        listOf(fourViews.id, threeViews.id)
                }
            }

            When("최근 열람 수가 같은 링크가 있으면") {
                Then("id가 큰 링크가 앞에 나온다") {
                    listLinks(owner, orderKey = "recent_view_count")
                        .contents
                        .map { it.id } shouldBe
                        listOf(fourViews.id, threeViews.id, twoViews.id, noViews.id, oldViews.id)
                }
            }

            When("정확히 14일 전과 그보다 1초 뒤에 열었으면") {
                beforeTest { recordViews(noViews, owner, now - 14.days, now - 14.days + 1.seconds) }

                Then("둘 다 최근 열람 수에 포함한다") {
                    listLinks(owner)
                        .contents
                        .single { it.id == noViews.id }
                        .recentViewCount shouldBe 2
                }
            }

            When("14일하고 1초 전에 열었으면") {
                beforeTest { recordViews(noViews, owner, now - 14.days - 1.seconds) }

                Then("최근 열람 수에 포함하지 않는다") {
                    listLinks(owner)
                        .contents
                        .single { it.id == noViews.id }
                        .recentViewCount shouldBe 0
                }
            }

            When("열람 수 순서로 한 페이지에 하나씩 조회하면") {
                Then("같은 열람 수를 포함해 중복 없이 이어진다") {
                    var cursor: String? = null
                    val ids =
                        List(5) {
                            val page = listLinks(owner, orderKey = "recent_view_count", size = 1, cursor = cursor)
                            cursor = page.nextCursor
                            page.contents
                                .single()
                                .id
                        }
                    ids shouldBe listOf(fourViews.id, threeViews.id, twoViews.id, noViews.id, oldViews.id)
                    cursor shouldBe null
                }
            }

            val cursorValue =
                LinkSearchCursorValue(
                    id = RandomFixture.randomId(),
                    recentViewCount = RandomFixture.randomInt(0, 10),
                    lastViewedAt = RandomFixture.randomPastInstant(),
                )
            listOf(
                Triple(LinkOrderKey.RECENT_VIEW_COUNT, "recent_view_count", cursorValue.copy(recentViewCount = null)),
                Triple(LinkOrderKey.RECENT_VIEW_COUNT, "recent_view_count", cursorValue.copy(id = null)),
                Triple(LinkOrderKey.LAST_VIEWED_AT, "last_viewed_at", cursorValue.copy(lastViewedAt = null)),
                Triple(LinkOrderKey.LAST_VIEWED_AT, "last_viewed_at", cursorValue.copy(id = null)),
            ).forEach { (key, orderKey, value) ->
                val field = if (value.id == null) "id" else "정렬 값"
                When("$orderKey 커서에 ${field}이 없으면") {
                    val cursor =
                        Base64CursorCodec.encode(
                            LinkSearchCursor(orderKey = key, direction = SortDirection.DESC, value = value),
                        )
                    val get = suspend { listLinks(owner, orderKey = orderKey, order = "desc", cursor = cursor) }

                    Then("커서 필드 누락 오류를 반환한다") {
                        shouldThrowWithMessage<BusinessException>(
                            ErrorCode.COMMON_CURSOR_FIELD_MISSING.message,
                        ) { get() }
                    }
                }
            }

            When("자주 찾는 링크를 삭제한 뒤 조회하면") {
                beforeTest { links.deleteById(fourViews.id!!) }

                Then("삭제한 링크와 그 열람 기록을 조회할 수 없다") {
                    listLinks(owner, isFrequent = true)
                        .contents
                        .map { it.id } shouldBe listOf(threeViews.id)
                    views
                        .findAllByLinkId(fourViews.id!!)
                        .shouldBeEmpty()
                }
            }
        }

        Given("공유 폴더의 다른 멤버 링크와 해당 링크를 세 번 연 멤버 및 열지 않은 멤버") {
            var reader = 0L
            var nonReader = 0L
            lateinit var shared: Link

            beforeTest {
                val owner = insertUser()
                val folder = folders.insert(FolderFixture.createSharedFolderOf(owner))
                reader = insertUser()
                nonReader = insertUser()
                listOf(reader, nonReader).forEach {
                    members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = it))
                }
                shared = insertLink(ownerId = owner, folderId = folder.id)
                recordViews(shared, reader, now, now - 1.days, now - 2.days)
            }

            When("열었던 멤버가 자주 찾는 링크를 조회하면") {
                Then("공유 링크와 자기 열람 수가 나온다") {
                    val result =
                        listLinks(reader, isFrequent = true)
                            .contents
                            .single()
                    result.id shouldBe shared.id
                    result.recentViewCount shouldBe 3
                }
            }

            When("열지 않았던 멤버가 같은 공유 링크를 조회하면") {
                Then("열람 횟수 0과 마지막 열람 null이 나오고 자주 찾는 목록에는 없다") {
                    val result =
                        listLinks(nonReader)
                            .contents
                            .single()
                    result.id shouldBe shared.id
                    result.recentViewCount shouldBe 0
                    result.lastViewedAt shouldBe null
                    listLinks(nonReader, isFrequent = true)
                        .contents
                        .shouldBeEmpty()
                }
            }

            When("열었던 멤버가 검색어와 폴더를 지정해 자주 찾는 링크를 조회하면") {
                Then("일치하는 공유 링크와 자기 열람 수가 나온다") {
                    val result =
                        listLinks(
                            reader,
                            isFrequent = true,
                            orderKey = "recent_view_count",
                            query =
                                shared.title
                                    .take(12)
                                    .trim(),
                            folderId = shared.folderId,
                        ).contents.single()
                    result.id shouldBe shared.id
                    result.recentViewCount shouldBe 3
                }
            }
        }

        Given("저장일·마지막 열람·제외 여부·소유자가 다른 오래된 링크") {
            var owner = 0L
            lateinit var unopenedSince100Days: Link
            lateinit var opened150DaysAgo: Link
            lateinit var unopenedSince120Days: Link
            lateinit var tooNew: Link
            lateinit var openedRecently: Link
            lateinit var excluded: Link
            lateinit var shared: Link

            beforeTest {
                owner = insertUser()
                unopenedSince100Days = insertLink(owner, now - 100.days)
                opened150DaysAgo = insertLink(owner, now - 400.days)
                unopenedSince120Days = insertLink(owner, now - 120.days)
                tooNew = insertLink(owner, now - 89.days)
                openedRecently = insertLink(owner, now - 120.days)
                excluded = insertLink(owner, now - 120.days, excludedAt = now, favoriteAt = now)
                val other = insertUser()
                val folder = folders.insert(FolderFixture.createSharedFolderOf(other))
                members.insertIfAbsent(FolderMemberFixture.createMember(folderId = folder.id!!, userId = owner))
                shared = insertLink(ownerId = other, createdAt = now - 120.days, folderId = folder.id)
                recordViews(opened150DaysAgo, owner, now - 150.days)
                recordViews(openedRecently, owner, now - 59.days)
            }

            When("잊고 있던 링크를 조회하면") {
                Then("제외하지 않은 오래된 내 링크 중 오랫동안 열지 않은 링크만 나온다") {
                    listLinks(owner, isForgotten = true)
                        .contents
                        .map { it.id }
                        .toSet() shouldBe
                        setOf(unopenedSince100Days.id, opened150DaysAgo.id, unopenedSince120Days.id)
                }
            }

            When("잊고 있던 링크를 제외하고 조회하면") {
                Then("나머지 링크가 나온다") {
                    listLinks(owner, isForgotten = false)
                        .contents
                        .map { it.id }
                        .toSet() shouldBe
                        setOf(tooNew.id, openedRecently.id, excluded.id, shared.id)
                }
            }

            When("잊고 있던 링크에서 제외한 뒤 조회하면") {
                beforeTest {
                    links.updateForgottenExclusion(
                        linkId = unopenedSince100Days.id!!,
                        forgottenExcludedAt = now,
                    )
                }

                Then("제외한 링크가 목록에서 빠진다") {
                    listLinks(owner, isForgotten = true)
                        .contents
                        .map { it.id }
                        .toSet() shouldBe
                        setOf(opened150DaysAgo.id, unopenedSince120Days.id)
                }
            }

            When("제외한 링크를 다시 포함하고 조회하면") {
                beforeTest { links.updateForgottenExclusion(linkId = excluded.id!!, forgottenExcludedAt = null) }

                Then("제외를 해제한 링크가 목록에 다시 나온다") {
                    listLinks(owner, isForgotten = true)
                        .contents
                        .map { it.id }
                        .toSet() shouldBe
                        setOf(unopenedSince100Days.id, opened150DaysAgo.id, unopenedSince120Days.id, excluded.id)
                }
            }

            When("잊고 있던 링크를 마지막 열람 시각으로 정렬하면") {
                Then("마지막으로 열거나 저장한 시각이 오래된 링크가 앞에 나온다") {
                    listLinks(owner, isForgotten = true, orderKey = "last_viewed_at")
                        .contents
                        .map { it.id } shouldBe
                        listOf(opened150DaysAgo.id, unopenedSince120Days.id, unopenedSince100Days.id)
                }
            }

            When("잊고 있던 링크를 한 페이지에 하나씩 조회하면") {
                Then("마지막 열람 시각 순서대로 중복 없이 이어진다") {
                    var cursor: String? = null
                    val ids =
                        List(3) {
                            val page =
                                listLinks(
                                    owner,
                                    isForgotten = true,
                                    orderKey = "last_viewed_at",
                                    size = 1,
                                    cursor = cursor,
                                )
                            cursor = page.nextCursor
                            page.contents
                                .single()
                                .id
                        }
                    ids shouldBe listOf(opened150DaysAgo.id, unopenedSince120Days.id, unopenedSince100Days.id)
                    cursor shouldBe null
                }
            }

            When("필터 없이 마지막 열람 시각 내림차순으로 조회하면") {
                Then("마지막으로 열거나 저장한 시각이 최근인 링크부터 id 내림차순으로 이어진다") {
                    listLinks(owner, orderKey = "last_viewed_at", order = "desc")
                        .contents
                        .map { it.id } shouldBe
                        listOf(
                            openedRecently.id,
                            tooNew.id,
                            unopenedSince100Days.id,
                            shared.id,
                            excluded.id,
                            unopenedSince120Days.id,
                            opened150DaysAgo.id,
                        )
                }
            }

            When("잊고 있던 링크 필터 없이 전체 또는 즐겨찾기로 조회하면") {
                Then("제외한 링크도 나온다") {
                    listLinks(owner)
                        .contents
                        .single { it.id == excluded.id }
                        .isFavorite shouldBe true
                    listLinks(owner, isFavorite = true)
                        .contents
                        .map { it.id } shouldBe listOf(excluded.id)
                }
            }

            When("저장 90일 또는 마지막 열람 60일이 정확히 지났으면") {
                lateinit var saveBoundary: Link
                lateinit var viewBoundary: Link
                beforeTest {
                    saveBoundary = insertLink(owner, now - 90.days)
                    viewBoundary = insertLink(owner, now - 120.days)
                    recordViews(viewBoundary, owner, now - 60.days)
                }

                Then("둘 다 잊고 있던 링크에 나온다") {
                    val ids =
                        listLinks(owner, isForgotten = true)
                            .contents
                            .map { it.id }
                            .toSet()
                    ids shouldBe
                        setOf(
                            unopenedSince100Days.id,
                            opened150DaysAgo.id,
                            unopenedSince120Days.id,
                            saveBoundary.id,
                            viewBoundary.id,
                        )
                }
            }

            When("저장 90일이나 마지막 열람 60일까지 1초 남았으면") {
                beforeTest {
                    insertLink(owner, now - 90.days + 1.seconds)
                    val link = insertLink(owner, now - 120.days)
                    recordViews(link, owner, now - 60.days + 1.seconds)
                }

                Then("둘 다 잊고 있던 링크에 나오지 않는다") {
                    listLinks(owner, isForgotten = true)
                        .contents
                        .map { it.id }
                        .toSet() shouldBe
                        setOf(unopenedSince100Days.id, opened150DaysAgo.id, unopenedSince120Days.id)
                }
            }

            When("원래 저장일이 120일 전인 북마크를 가져왔으면") {
                lateinit var imported: Link
                beforeTest {
                    imported =
                        links.insert(LinkFixture.createImportedLinkOf(ownerId = owner, createdAt = now - 120.days))
                }

                Then("원래 저장일을 기준으로 잊고 있던 링크에 나온다") {
                    listLinks(owner, isForgotten = true)
                        .contents
                        .single { it.id == imported.id }
                        .lastViewedAt shouldBe
                        null
                }
            }

            When("120일 전에 저장하고 최근 14일에 세 번 연 링크가 있으면") {
                beforeTest {
                    val link = insertLink(owner, now - 120.days)
                    recordViews(link, owner, now, now - 1.days, now - 2.days)
                }

                Then("두 필터를 함께 지정한 목록은 비어 있다") {
                    listLinks(owner, isFrequent = true, isForgotten = true)
                        .contents
                        .shouldBeEmpty()
                }
            }
        }

        Given("멤버가 아닌 사람이 읽는 공개 폴더") {
            var folderId = 0L

            beforeTest {
                val owner = insertUser()
                folderId =
                    folders
                        .insert(
                            FolderFixture
                                .createSharedFolderOf(owner)
                                .withPublication(),
                        ).id!!
            }

            When("열람 기준 필터를 지정하면") {
                val requests =
                    listOf(true to null, false to null, null to true, null to false).map { (frequent, forgotten) ->
                        suspend {
                            service.getPublicLinks(
                                folderId = folderId,
                                query = null,
                                isFavorite = null,
                                orderKey = null,
                                order = null,
                                scrollRequest = ScrollRequest(),
                                isFrequent = frequent,
                                isForgotten = forgotten,
                            )
                        }
                    }

                Then("필터의 값과 관계없이 잘못된 필터 오류를 반환한다") {
                    requests.forEach { get ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_FILTER.message) { get() }
                    }
                }
            }

            When("열람 기준 정렬 키를 지정하면") {
                val requests =
                    listOf("recent_view_count", "last_viewed_at").map { key ->
                        suspend {
                            service.getPublicLinks(
                                folderId = folderId,
                                query = null,
                                isFavorite = null,
                                orderKey = key,
                                order = null,
                                scrollRequest = ScrollRequest(),
                            )
                        }
                    }

                Then("잘못된 정렬 오류를 반환한다") {
                    requests.forEach { get ->
                        shouldThrowWithMessage<BusinessException>(ErrorCode.COMMON_INVALID_SORT_ORDER.message) { get() }
                    }
                }
            }
        }
    })
