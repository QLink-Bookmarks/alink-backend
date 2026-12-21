package com.arcalinki

import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.config.SecurityConfig
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.domain.LinkStatus
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.support.ServiceTestEnvironment
import com.arcalinki.support.fixture.ActionFixture
import com.arcalinki.support.fixture.FolderFixture
import com.arcalinki.support.fixture.FolderMemberFixture
import com.arcalinki.support.fixture.LinkFixture
import com.arcalinki.support.fixture.RandomFixture
import com.arcalinki.support.fixture.UserFixture
import com.arcalinki.support.fixture.withPublication
import com.arcalinki.support.koinGet
import com.arcalinki.user.repository.UserRepository
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

class ServerTest :
    StringSpec({
        "application context starts with PostgreSQL testcontainer" {
            testApplication {
                environment {
                    config = ServiceTestEnvironment.applicationConfig()
                }

                client
                    .get("/")
                    .status shouldBe HttpStatusCode.OK
            }
        }

        "privacy PUT requires auth and uses the regular Boolean request parser" {
            val config = ServiceTestEnvironment.applicationConfig()
            val userId = RandomFixture.randomId()
            val token =
                JWT
                    .create()
                    .withSubject(userId.toString())
                    .withClaim("role", Role.NORMAL.name)
                    .sign(
                        Algorithm.HMAC256(
                            SecurityConfig
                                .from(config)
                                .jwtSecret,
                        ),
                    )
            val path = "/api/folders/${RandomFixture.randomId()}/privacy"

            testApplication {
                environment { this.config = config }

                client
                    .get(path)
                    .status shouldBe HttpStatusCode.NotFound
                val unauthorized = client.put(path)
                unauthorized.status shouldBe HttpStatusCode.Unauthorized
                unauthorized.headers
                    .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")

                val missingLink = client.get("/api/links/${RandomFixture.randomId()}")
                missingLink.status shouldBe HttpStatusCode.NotFound
                missingLink.headers
                    .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
                apiErrorCode(missingLink.bodyAsText()) shouldBe ErrorCode.LINK_NOT_FOUND.code

                val malformedBodies =
                    listOf("{}", """{"name":"공개 폴더","isPublic":1}""", """{"name":"공개 폴더","isPublic":"true"}""")
                for (body in malformedBodies) {
                    val badRequest =
                        client.put(path.removeSuffix("/privacy")) {
                            bearerAuth(token)
                            contentType(ContentType.Application.Json)
                            setBody(body)
                        }

                    badRequest.status shouldBe HttpStatusCode.BadRequest
                    badRequest.headers
                        .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
                    apiErrorCode(badRequest.bodyAsText()) shouldBe ErrorCode.COMMON_BAD_REQUEST.code
                }

                for (privacyPath in listOf(path, "/api/links/${RandomFixture.randomId()}/privacy")) {
                    for (body in listOf(
                        "{}",
                        """{"isPublic":null}""",
                        """{"isPublic":1}""",
                        """{"isPublic":[]}""",
                    )) {
                        val response =
                            client.put(privacyPath) {
                                bearerAuth(token)
                                contentType(ContentType.Application.Json)
                                setBody(body)
                            }
                        response.status shouldBe HttpStatusCode.BadRequest
                        apiErrorCode(response.bodyAsText()) shouldBe ErrorCode.COMMON_BAD_REQUEST.code
                    }
                }

                val validRequest =
                    client.put(path.removeSuffix("/privacy")) {
                        bearerAuth(token)
                        contentType(ContentType.Application.Json)
                        setBody("""{"name":"공개 폴더","isShared":null}""")
                    }
                validRequest.status shouldBe HttpStatusCode.NotFound
                apiErrorCode(validRequest.bodyAsText()) shouldBe ErrorCode.FOLDER_OWNER_NOT_FOUND.code

                val createBody = """{"name":"공개 폴더"}"""
                val createWithDefault =
                    client.post("/api/folders") {
                        bearerAuth(token)
                        contentType(ContentType.Application.Json)
                        setBody(createBody)
                    }
                createWithDefault.status shouldBe HttpStatusCode.NotFound
                apiErrorCode(createWithDefault.bodyAsText()) shouldBe ErrorCode.FOLDER_OWNER_NOT_FOUND.code

                val createWithNull =
                    client.post("/api/folders") {
                        bearerAuth(token)
                        contentType(ContentType.Application.Json)
                        setBody("""{"name":"공개 폴더","isPublic":null}""")
                    }
                createWithNull.status shouldBe HttpStatusCode.BadRequest
                apiErrorCode(createWithNull.bodyAsText()) shouldBe ErrorCode.COMMON_BAD_REQUEST.code

                val publicNotFound = client.get("/api/links?folderId=${RandomFixture.randomId()}&cursor=invalid")
                publicNotFound.status shouldBe HttpStatusCode.NotFound
                publicNotFound.headers
                    .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
                apiErrorCode(publicNotFound.bodyAsText()) shouldBe ErrorCode.FOLDER_NOT_FOUND.code
            }
        }

        "existing read routes select the member or guest projection and keep writes authenticated" {
            val config = ServiceTestEnvironment.applicationConfig()
            val users = koinGet<UserRepository>()
            val folders = koinGet<FolderRepository>()
            val members = koinGet<FolderMemberRepository>()
            val links = koinGet<LinkRepository>()
            val actions = koinGet<ActionRepository>()
            val tx = koinGet<TransactionRunner>()
            val identities =
                tx.required {
                    List(3) {
                        users
                            .insert(UserFixture.createRandomValidUser())
                            .id!!
                    }
                }
            val (owner, member, outsider) = identities
            val (folder, privateFolder) =
                tx.required {
                    val shared =
                        folders
                            .insert(
                                FolderFixture
                                    .createSharedFolderOf(owner)
                                    .withPublication(),
                            ).id!!
                    members.insertIfAbsent(FolderMemberFixture.createMember(folderId = shared, userId = member))
                    shared to
                        folders
                            .insert(FolderFixture.createValidUnsharedFolder(owner))
                            .id!!
                }
            val (publicLink, privateLink) =
                tx.required {
                    val visible =
                        links
                            .insert(
                                LinkFixture.createRandomLinkOf(ownerId = owner, folderId = folder, isPublic = true),
                            ).id!!
                    val hidden =
                        links
                            .insert(LinkFixture.createRandomLinkOf(ownerId = owner, folderId = folder))
                            .id!!
                    visible to hidden
                }
            val publicAction =
                tx.required {
                    actions
                        .insert(
                            ActionFixture.createOverdueCompletedActionOf(linkId = publicLink, ownerId = owner),
                        ).also {
                            actions.insert(ActionFixture.createRandomActionOf(linkId = privateLink, ownerId = member))
                        }
                }
            val jwtSecret =
                SecurityConfig
                    .from(config)
                    .jwtSecret

            fun token(userId: Long): String =
                JWT
                    .create()
                    .withSubject(userId.toString())
                    .withClaim("role", Role.NORMAL.name)
                    .sign(Algorithm.HMAC256(jwtSecret))

            val folderPath = "/api/folders/$folder"
            val detailPath = "/api/links/$publicLink"
            val linksPath = "/api/links?folderId=$folder&size=1"
            val actionsPath = "/api/todos?size=1"
            try {
                testApplication {
                    environment { this.config = config }

                    val publicFolder =
                        client
                            .get(folderPath)
                            .readData()
                    publicFolder.keys shouldBe setOf("id", "name", "emoji", "myLinkCounts")
                    publicFolder.getValue("myLinkCounts") shouldBe JsonPrimitive(0)
                    publicFolder
                        .getValue("id")
                        .jsonPrimitive.long shouldBe folder
                    client
                        .get(folderPath) { bearerAuth(token(outsider)) }
                        .readData() shouldBe publicFolder
                    for (viewer in listOf(owner, member)) {
                        val memberFolder =
                            client
                                .get(folderPath) { bearerAuth(token(viewer)) }
                                .readData()
                        memberFolder
                            .getValue("ownerId")
                            .jsonPrimitive.long shouldBe owner
                        memberFolder.getValue("isPublic") shouldBe JsonPrimitive(true)
                        memberFolder.containsKey("turnsPublicAt") shouldBe false
                        val detail =
                            client
                                .get(detailPath) { bearerAuth(token(viewer)) }
                                .readData()
                        detail.containsKey("memo") shouldBe true
                        detail.getValue("isPublic") shouldBe JsonPrimitive(true)
                        detail.containsKey("turnsPublicAt") shouldBe false
                        detail
                            .getValue("isOwner")
                            .jsonPrimitive.content shouldBe (viewer == owner).toString()
                        client
                            .get("/api/links/$privateLink") { bearerAuth(token(viewer)) }
                            .status shouldBe
                            HttpStatusCode.OK
                    }

                    for (filter in listOf(
                        "isOwner",
                        "isOwner=",
                        "isOwner=TRUE",
                        "isOwner=1",
                        "isOwner=true&isOwner=true",
                        "isOwner=true&isOwner=false",
                    )) {
                        val rejected = client.get("/api/folders?$filter") { bearerAuth(token(member)) }
                        rejected.status shouldBe HttpStatusCode.BadRequest
                        val expectedCode =
                            if (filter ==
                                "isOwner"
                            ) {
                                ErrorCode.COMMON_BAD_REQUEST
                            } else {
                                ErrorCode.COMMON_INVALID_FILTER
                            }
                        apiErrorCode(rejected.bodyAsText()) shouldBe expectedCode.code
                    }
                    for (filter in listOf(true, false)) {
                        val filtered = client.get("/api/folders?isOwner=$filter") { bearerAuth(token(member)) }
                        filtered.status shouldBe HttpStatusCode.OK
                    }

                    val guestDetail =
                        client
                            .get(detailPath)
                            .readData()
                    client
                        .get(detailPath) { bearerAuth(token(outsider)) }
                        .readData() shouldBe guestDetail
                    guestDetail.keys shouldBe
                        setOf(
                            "id",
                            "folderId",
                            "title",
                            "url",
                            "folderName",
                            "folderEmoji",
                            "actions",
                            "todos",
                            "thumbnailUrl",
                            "faviconUrl",
                            "isVideo",
                            "content",
                            "access",
                        )
                    guestDetail.getValue("todos") shouldBe JsonNull
                    guestDetail.getValue("actions") shouldBe JsonNull

                    val guestLinks =
                        client
                            .get(linksPath)
                            .readData()
                    client
                        .get(linksPath) { bearerAuth(token(outsider)) }
                        .readData() shouldBe guestLinks
                    guestLinks
                        .getValue("hasNext")
                        .jsonPrimitive.content shouldBe "false"
                    val listedLink =
                        guestLinks
                            .getValue("contents")
                            .jsonArray
                            .single()
                            .jsonObject
                    listedLink.keys shouldBe
                        setOf("id", "title", "url", "thumbnailUrl", "faviconUrl", "isVideo", "contentExcerpt")
                    listedLink
                        .getValue("id")
                        .jsonPrimitive.long shouldBe publicLink
                    val memberLinks =
                        client
                            .get(linksPath) { bearerAuth(token(member)) }
                            .readData()
                    memberLinks
                        .getValue("hasNext")
                        .jsonPrimitive.content shouldBe "true"
                    val publishedMemberLinksPath = "$linksPath&isPublic=true"
                    val publishedMemberLinks =
                        client
                            .get(publishedMemberLinksPath) { bearerAuth(token(member)) }
                            .readData()
                    for (includeActions in listOf(true, false)) {
                        client
                            .get("$linksPath&includeTodos=$includeActions")
                            .readData() shouldBe guestLinks
                    }
                    val withActions =
                        client
                            .get(
                                "$publishedMemberLinksPath&includeTodos=true",
                            ) { bearerAuth(token(member)) }
                            .readData()
                    withActions shouldBe publishedMemberLinks
                    val publishedMemberLink =
                        publishedMemberLinks
                            .getValue("contents")
                            .jsonArray
                            .single()
                            .jsonObject
                    publishedMemberLink
                        .getValue("todoCounts")
                        .jsonObject
                        .getValue("completed") shouldBe
                        JsonPrimitive(1)
                    val linkWithoutActions =
                        client
                            .get("$publishedMemberLinksPath&includeTodos=false") { bearerAuth(token(member)) }
                            .readContents()
                            .single()
                    linkWithoutActions
                        .getValue("todoCounts")
                        .jsonObject shouldBe
                        JsonObject(listOf("open", "dueSoon", "overdue", "completed").associateWith { JsonPrimitive(0) })
                    linkWithoutActions - setOf("todoCounts", "actionCounts") shouldBe
                        publishedMemberLink - setOf("todoCounts", "actionCounts")
                    for ((filter, id) in listOf(true to publicLink, false to privateLink)) {
                        val filtered = client.get("$linksPath&isPublic=$filter") { bearerAuth(token(member)) }
                        filtered.headers
                            .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
                        val entry =
                            filtered
                                .readData()
                                .getValue("contents")
                                .jsonArray
                                .single()
                                .jsonObject
                        entry
                            .getValue("id")
                            .jsonPrimitive.long shouldBe id
                        entry.getValue("isPublic") shouldBe JsonPrimitive(filter)
                        entry.containsKey("turnsPublicAt") shouldBe false
                    }
                    client
                        .get("$linksPath&isPublic=true")
                        .readData() shouldBe guestLinks
                    for (viewer in listOf<Long?>(null, outsider)) {
                        val filtered = client.get("$linksPath&isPublic=false") { viewer?.let { bearerAuth(token(it)) } }
                        filtered.status shouldBe HttpStatusCode.OK
                        filtered
                            .readData()
                            .getValue("contents")
                            .jsonArray
                            .isEmpty() shouldBe true
                        filtered.headers
                            .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
                    }
                    for (filter in listOf(
                        "isPublic",
                        "isPublic=",
                        "isPublic=TRUE",
                        "isPublic=1",
                        "isPublic=true&isPublic=true",
                        "isPublic=true&isPublic=false",
                        "isRecent=recent",
                        "isRecent=True",
                        "isRecent=",
                        "isRecent=true&isRecent=true",
                        "isRecent=true&isRecent=false",
                    )) {
                        val rejected = client.get("$linksPath&$filter")
                        rejected.status shouldBe HttpStatusCode.BadRequest
                        rejected.headers
                            .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
                        val expectedCode =
                            if (filter ==
                                "isPublic"
                            ) {
                                ErrorCode.COMMON_BAD_REQUEST
                            } else {
                                ErrorCode.COMMON_INVALID_FILTER
                            }
                        apiErrorCode(rejected.bodyAsText()) shouldBe expectedCode.code
                    }
                    for (filter in listOf(
                        "includeTodos=",
                        "includeTodos=True",
                        "includeTodos=${RandomFixture.randomId()}",
                        "includeTodos=true&includeTodos=true",
                        "includeTodos=true&includeTodos=false",
                    )) {
                        for (viewer in listOf<Long?>(null, member)) {
                            val rejected = client.get("$linksPath&$filter") { viewer?.let { bearerAuth(token(it)) } }
                            rejected.status shouldBe HttpStatusCode.BadRequest
                            apiErrorCode(rejected.bodyAsText()) shouldBe ErrorCode.COMMON_INVALID_FILTER.code
                        }
                    }
                    for (filter in listOf(
                        "isOwner",
                        "isOwner=",
                        "isOwner=TRUE",
                        "isOwner=1",
                        "isOwner=true&isOwner=true",
                        "isOwner=true&isOwner=false",
                        "status=",
                        "status=${RandomFixture.randomId()}",
                        "status=F&status=F",
                        "status=F&status=G",
                    )) {
                        val rejected = client.get("/api/links?$filter") { bearerAuth(token(member)) }
                        rejected.status shouldBe HttpStatusCode.BadRequest
                        val expectedCode =
                            if (filter ==
                                "isOwner"
                            ) {
                                ErrorCode.COMMON_BAD_REQUEST
                            } else {
                                ErrorCode.COMMON_INVALID_FILTER
                            }
                        apiErrorCode(rejected.bodyAsText()) shouldBe expectedCode.code
                    }
                    val previousCursor =
                        memberLinks
                            .getValue("nextCursor")
                            .jsonPrimitive.content
                    val wrongCursor =
                        client.get("$linksPath&isPublic=true") {
                            bearerAuth(token(member))
                            url.parameters
                                .append("cursor", previousCursor)
                        }
                    wrongCursor.readData().getValue("contents").jsonArray.map { it.jsonObject }.all {
                        it
                            .getValue("id")
                            .jsonPrimitive.long ==
                            publicLink
                    } shouldBe
                        true

                    val anonymousActions = client.get(actionsPath)
                    anonymousActions.status shouldBe HttpStatusCode.Unauthorized
                    anonymousActions.headers
                        .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
                    client
                        .get(actionsPath) { bearerAuth(token(outsider)) }
                        .readContents()
                        .isEmpty() shouldBe true
                    client
                        .get(actionsPath) { bearerAuth(token(member)) }
                        .readData()
                        .getValue("contents")
                        .jsonArray
                        .single()
                        .jsonObject
                        .containsKey("reminderAt") shouldBe true

                    val missingLink = client.get("/api/links/${RandomFixture.randomId()}")
                    val hiddenLink = client.get("/api/links/$privateLink")
                    hiddenLink.status shouldBe HttpStatusCode.NotFound
                    hiddenLink.bodyAsText() shouldBe missingLink.bodyAsText()
                    client
                        .get("/api/links/$privateLink") { bearerAuth(token(outsider)) }
                        .bodyAsText() shouldBe
                        missingLink.bodyAsText()
                    val missingFolder = client.get("/api/folders/${RandomFixture.randomId()}")
                    val hiddenFolder = client.get("/api/folders/$privateFolder")
                    hiddenFolder.status shouldBe HttpStatusCode.NotFound
                    hiddenFolder.bodyAsText() shouldBe missingFolder.bodyAsText()

                    for (path in listOf(folderPath, detailPath, linksPath, actionsPath)) {
                        val malformed = client.get(path) { bearerAuth("invalid") }
                        malformed.status shouldBe HttpStatusCode.Unauthorized
                        malformed.headers
                            .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
                    }

                    client
                        .get("/api/links?folderId=0") { bearerAuth(token(owner)) }
                        .readData()
                        .getValue("contents")
                        .jsonArray.size shouldBe 0
                    val api =
                        Json
                            .parseToJsonElement(
                                client
                                    .get("/openapi")
                                    .bodyAsText(),
                            ).jsonObject
                    val apiPaths =
                        api
                            .getValue("paths")
                            .jsonObject
                    for (path in listOf("/api/folders/{id}/privacy", "/api/links/{id}/privacy")) {
                        apiPaths
                            .getValue(path)
                            .jsonObject
                            .containsKey("put") shouldBe true
                        apiPaths
                            .getValue(path)
                            .jsonObject
                            .containsKey("get") shouldBe false
                    }
                    val linkListOperation =
                        apiPaths
                            .getValue("/api/links")
                            .jsonObject
                            .getValue("get")
                            .jsonObject
                    val publicFilter =
                        linkListOperation
                            .getValue("parameters")
                            .jsonArray
                            .single {
                                it.jsonObject
                                    .getValue("name")
                                    .jsonPrimitive.content == "isPublic"
                            }.jsonObject
                    publicFilter
                        .getValue("description")
                        .jsonPrimitive.content
                        .contains("COM_400_0003") shouldBe true
                    linkListOperation
                        .getValue("responses")
                        .jsonObject
                        .getValue("400")
                        .toString()
                        .contains("COM_400_0004") shouldBe true
                    for (path in listOf("/api/folders/{id}", "/api/links/{id}", "/api/links")) {
                        val operation =
                            apiPaths
                                .getValue(path)
                                .jsonObject
                                .getValue("get")
                                .jsonObject
                        operation
                            .getValue("description")
                            .jsonPrimitive.content
                            .contains("선택이에요") shouldBe true
                        operation.containsKey("x-optional-auth") shouldBe false
                        operation
                            .getValue("responses")
                            .jsonObject
                            .getValue("200")
                            .toString()
                            .contains("anyOf") shouldBe false
                    }
                    val actionsOperation =
                        apiPaths
                            .getValue("/api/todos")
                            .jsonObject
                            .getValue("get")
                            .jsonObject
                    actionsOperation.getValue("deprecated") shouldBe JsonPrimitive(true)
                    apiPaths
                        .getValue("/api/actions")
                        .jsonObject
                        .getValue("get")
                        .jsonObject
                        .get("deprecated")
                        ?.jsonPrimitive
                        ?.boolean
                        .let { it ?: false } shouldBe false
                    actionsOperation
                        .getValue("security")
                        .toString()
                        .contains("bearerAuth") shouldBe true
                    actionsOperation
                        .getValue("parameters")
                        .toString()
                        .contains("folderId") shouldBe false

                    val oldRoute = client.get("/api/public-folders/$folder")
                    oldRoute.status shouldBe HttpStatusCode.NotFound
                    val actionPath = "/api/todos/${publicAction.id}"
                    for ((method, path) in listOf(
                        HttpMethod.Get to "/api/folders",
                        HttpMethod.Get to "/api/links",
                        HttpMethod.Get to "/api/links?folderId=0",
                        HttpMethod.Get to "/api/todos",
                        HttpMethod.Get to "/api/todos/counts",
                        HttpMethod.Get to "/api/actions",
                        HttpMethod.Get to "/api/actions/counts",
                        HttpMethod.Post to "/api/actions",
                        HttpMethod.Put to "/api/actions/${publicAction.id}",
                        HttpMethod.Get to "$folderPath/members",
                        HttpMethod.Post to "/api/folders",
                        HttpMethod.Put to folderPath,
                        HttpMethod.Put to "$folderPath/privacy",
                        HttpMethod.Delete to folderPath,
                        HttpMethod.Post to folderPath,
                        HttpMethod.Put to "$folderPath/members",
                        HttpMethod.Delete to "$folderPath/members/$member",
                        HttpMethod.Put to "$folderPath/owner",
                        HttpMethod.Post to "/api/links",
                        HttpMethod.Put to "/api/links/ai",
                        HttpMethod.Put to detailPath,
                        HttpMethod.Put to "$detailPath/privacy",
                        HttpMethod.Patch to detailPath,
                        HttpMethod.Delete to detailPath,
                        HttpMethod.Put to "$detailPath/favorite",
                        HttpMethod.Post to "$detailPath/copy",
                        HttpMethod.Post to "/api/todos",
                        HttpMethod.Put to actionPath,
                        HttpMethod.Put to "$actionPath/completed",
                        HttpMethod.Delete to actionPath,
                    )) {
                        val denied = client.request(path) { this.method = method }
                        denied.status shouldBe HttpStatusCode.Unauthorized
                        apiErrorCode(denied.bodyAsText()) shouldBe ErrorCode.AUTH_ACCESS_TOKEN_MISSING.code
                    }

                    val outsiderWrite =
                        client.patch(detailPath) {
                            bearerAuth(token(outsider))
                            contentType(ContentType.Application.Json)
                            setBody("{}")
                        }
                    outsiderWrite.status shouldBe HttpStatusCode.Forbidden

                    suspend fun setPrivacy(
                        path: String,
                        isPublic: Boolean,
                    ) = client
                        .put("$path/privacy") {
                            bearerAuth(token(owner))
                            contentType(ContentType.Application.Json)
                            setBody("""{"isPublic":$isPublic}""")
                        }.readData()

                    val folderPublication =
                        tx.readOnly {
                            folders
                                .findById(folder)
                                ?.turnsPublicAt
                        }
                    val linkPublication =
                        tx.readOnly {
                            links
                                .findById(publicLink)
                                ?.turnsPublicAt
                        }
                    folderPublication shouldNotBe null
                    linkPublication shouldNotBe null
                    val published = JsonObject(mapOf("isPublic" to JsonPrimitive(true)))
                    setPrivacy(folderPath, true) shouldBe published
                    tx.readOnly {
                        folders
                            .findById(folder)
                            ?.turnsPublicAt
                    } shouldBe folderPublication
                    setPrivacy(detailPath, true) shouldBe published
                    tx.readOnly {
                        links
                            .findById(publicLink)
                            ?.turnsPublicAt
                    } shouldBe linkPublication
                    setPrivacy(detailPath, false) shouldBe JsonObject(mapOf("isPublic" to JsonPrimitive(false)))
                    tx.readOnly {
                        links
                            .findById(publicLink)
                            ?.turnsPublicAt
                    } shouldBe null
                    client
                        .get(detailPath)
                        .status shouldBe HttpStatusCode.NotFound
                    setPrivacy(detailPath, true) shouldBe published
                    val republished =
                        tx.readOnly {
                            links
                                .findById(publicLink)
                                ?.turnsPublicAt
                        }
                    republished shouldNotBe null
                    republished shouldNotBe linkPublication

                    val privateTitle = "비공개 AI 원본 ${RandomFixture.randomId()}"
                    val privateAction = "비공개 AI 액션 ${RandomFixture.randomId()}"
                    val privateUrl = "https://example.test/${RandomFixture.randomId()}"
                    val privateCreate =
                        client.post("/api/links") {
                            bearerAuth(token(owner))
                            contentType(ContentType.Application.Json)
                            setBody(
                                """{"folderId":$folder,"url":"$privateUrl","title":"$privateTitle",""" +
                                    """"tags":[],"sourceType":"INPUT",""" +
                                    """"memo":"비공개 메모","isPublic":false,"todos":[{"title":"$privateAction"}]}""",
                            )
                        }
                    privateCreate.status shouldBe HttpStatusCode.Created
                    val privateId =
                        Json
                            .parseToJsonElement(privateCreate.bodyAsText())
                            .jsonObject
                            .getValue("data")
                            .jsonObject
                            .getValue("id")
                            .jsonPrimitive.long
                    val privatePath = "/api/links/$privateId"

                    suspend fun assertPrivateAiLink() {
                        val privateDetail =
                            client
                                .get(privatePath) { bearerAuth(token(owner)) }
                                .readData()
                        privateDetail.getValue("isPublic") shouldBe JsonPrimitive(false)
                        privateDetail
                            .getValue("todos")
                            .jsonArray
                            .single()
                            .jsonObject
                            .getValue("title") shouldBe
                            JsonPrimitive(privateAction)
                        client
                            .get(privatePath)
                            .status shouldBe HttpStatusCode.NotFound
                        client
                            .get(
                                "/api/links?folderId=$folder",
                            ).readContents()
                            .map {
                                it
                                    .getValue("id")
                                    .jsonPrimitive.long
                            } shouldBe
                            listOf(publicLink)
                        client
                            .get("/api/todos")
                            .status shouldBe HttpStatusCode.Unauthorized
                        client
                            .get(detailPath)
                            .readData()
                            .getValue("todos") shouldBe JsonNull
                    }

                    assertPrivateAiLink()
                    val failedAi =
                        client.put("/api/links/ai") {
                            bearerAuth(token(owner))
                            contentType(ContentType.Application.Json)
                            setBody(
                                """{"id":$privateId,"folderId":$folder,"url":"$privateUrl",""" +
                                    """"userProviderId":${RandomFixture.randomId()},"modelId":${RandomFixture.randomId()}}""",
                            )
                        }
                    failedAi.status shouldBe HttpStatusCode.NotFound
                    apiErrorCode(failedAi.bodyAsText()) shouldBe ErrorCode.AI_USER_PROVIDER_NOT_FOUND.code
                    assertPrivateAiLink()

                    val move =
                        client.patch(detailPath) {
                            bearerAuth(token(owner))
                            contentType(ContentType.Application.Json)
                            setBody("""{"folderId":$privateFolder}""")
                        }
                    move
                        .readData()
                        .getValue("isPublic") shouldBe JsonPrimitive(false)
                    client
                        .get(detailPath)
                        .status shouldBe HttpStatusCode.NotFound
                    client
                        .get(linksPath)
                        .readData()
                        .getValue("contents")
                        .jsonArray.size shouldBe 0
                    client
                        .get(actionsPath)
                        .status shouldBe HttpStatusCode.Unauthorized

                    val failedLinkId =
                        tx.required {
                            links.insert(
                                LinkFixture.createRandomLinkOf(
                                    ownerId = owner,
                                    folderId = folder,
                                    status = LinkStatus.F,
                                ),
                            )
                            links.insert(LinkFixture.createRandomLinkOf(ownerId = member, status = LinkStatus.C))
                            links
                                .insert(LinkFixture.createRandomLinkOf(ownerId = member, status = LinkStatus.F))
                                .id!!
                        }
                    val failedLinks =
                        client
                            .get(
                                "/api/links?isOwner=true&status=F",
                            ) { bearerAuth(token(member)) }
                            .readContents()
                    failedLinks.map {
                        it
                            .getValue("id")
                            .jsonPrimitive.long
                    } shouldBe listOf(failedLinkId)
                    failedLinks
                        .single()
                        .getValue("status") shouldBe JsonPrimitive("F")
                    client
                        .get("/api/links?isOwner=true&status=f") { bearerAuth(token(member)) }
                        .readContents() shouldBe
                        failedLinks
                }
            } finally {
                ServiceTestEnvironment.start()
                val cleanupUsers = koinGet<UserRepository>()
                koinGet<TransactionRunner>().required { identities.forEach { cleanupUsers.deleteById(it) } }
            }
        }

        "folder-scoped lists recheck the same token after folder access is lost" {
            val config = ServiceTestEnvironment.applicationConfig()
            val users = koinGet<UserRepository>()
            val folders = koinGet<FolderRepository>()
            val members = koinGet<FolderMemberRepository>()
            val links = koinGet<LinkRepository>()
            val actions = koinGet<ActionRepository>()
            val tx = koinGet<TransactionRunner>()
            val identities =
                tx.required {
                    List(2) {
                        users
                            .insert(UserFixture.createRandomValidUser())
                            .id!!
                    }
                }
            val (owner, member) = identities
            val algorithm =
                Algorithm.HMAC256(
                    SecurityConfig
                        .from(config)
                        .jwtSecret,
                )

            fun token(userId: Long): String =
                JWT
                    .create()
                    .withSubject(userId.toString())
                    .withClaim("role", Role.NORMAL.name)
                    .sign(algorithm)

            val ownerToken = token(owner)
            val memberToken = token(member)
            val scopedFolders =
                tx.required {
                    listOf(owner to true, owner to false, member to true).map { (folderOwner, isPublic) ->
                        val collaborator = if (folderOwner == owner) member else owner
                        val folder =
                            folders.insert(
                                FolderFixture
                                    .createSharedFolderOf(folderOwner)
                                    .withPublication(isPublic),
                            )
                        val folderId = folder.id!!
                        members.insertIfAbsent(
                            FolderMemberFixture.createOwnerMember(folderId = folderId, userId = folderOwner),
                        )
                        members.insertIfAbsent(
                            FolderMemberFixture.createMember(folderId = folderId, userId = collaborator),
                        )
                        for ((writer, linkVisibility) in listOf(owner to isPublic, member to false)) {
                            val link =
                                links.insert(
                                    LinkFixture.createRandomLinkOf(
                                        ownerId = writer,
                                        folderId = folderId,
                                        isPublic = linkVisibility,
                                    ),
                                )
                            actions.insert(
                                ActionFixture.createOverdueCompletedActionOf(linkId = link.id!!, ownerId = writer),
                            )
                        }
                        folder
                    }
                }
            try {
                testApplication {
                    environment { this.config = config }

                    for (folder in scopedFolders) {
                        val folderId = folder.id!!
                        val folderPath = "/api/folders/$folderId"
                        val linksPath = "/api/links?folderId=$folderId"
                        val actionsPath = "/api/todos"
                        val memberLinks =
                            client
                                .get(linksPath) { bearerAuth(memberToken) }
                                .readContents()
                        val memberActions =
                            client
                                .get(actionsPath) { bearerAuth(memberToken) }
                                .readContents()
                        memberLinks.size shouldBe 2
                        memberLinks.all { "todoCounts" in it } shouldBe true
                        val folderLinkIds =
                            memberLinks
                                .map {
                                    it
                                        .getValue("id")
                                        .jsonPrimitive.long
                                }.toSet()
                        val memberAction =
                            memberActions.single {
                                it
                                    .getValue("linkId")
                                    .jsonPrimitive.long in
                                    folderLinkIds
                            }
                        memberAction.containsKey("reminderAt") shouldBe true
                        val memberLinkId =
                            memberAction
                                .getValue("linkId")
                                .jsonPrimitive.long
                        val memberActionId =
                            memberAction
                                .getValue("id")
                                .jsonPrimitive.long
                        val ownerLinks =
                            client
                                .get(linksPath) { bearerAuth(ownerToken) }
                                .readContents()
                        val ownerActions =
                            client
                                .get(actionsPath) { bearerAuth(ownerToken) }
                                .readContents()
                        ownerLinks.size shouldBe 2
                        val ownerAction =
                            ownerActions.single {
                                it
                                    .getValue("linkId")
                                    .jsonPrimitive.long in
                                    folderLinkIds
                            }
                        ownerAction.containsKey("reminderAt") shouldBe true
                        val ownerLinkId =
                            ownerAction
                                .getValue("linkId")
                                .jsonPrimitive.long

                        val ownedLinkPath = "/api/links/$memberLinkId"
                        val beforeOwnedDetail =
                            client
                                .get(ownedLinkPath) { bearerAuth(memberToken) }
                                .readData()

                        val accessChange =
                            if (folder.isOwnedBy(member)) {
                                client.put("$folderPath/owner") {
                                    bearerAuth(memberToken)
                                    contentType(ContentType.Application.Json)
                                    setBody("""{"ownerId":$owner}""")
                                }
                            } else {
                                client.delete("$folderPath/members/$member") {
                                    bearerAuth(if (folder.isPublished) ownerToken else memberToken)
                                }
                            }
                        accessChange.status shouldBe HttpStatusCode.OK

                        if (folder.isPublished) {
                            client
                                .get(folderPath) { bearerAuth(memberToken) }
                                .readData() shouldBe
                                client
                                    .get(folderPath)
                                    .readData()
                            val guestLinks =
                                client
                                    .get(linksPath)
                                    .readContents()
                            client
                                .get(linksPath) { bearerAuth(memberToken) }
                                .readContents() shouldBe guestLinks
                            guestLinks
                                .single()
                                .keys shouldBe
                                setOf("id", "title", "url", "thumbnailUrl", "faviconUrl", "isVideo", "contentExcerpt")
                            guestLinks
                                .single()
                                .getValue("id")
                                .jsonPrimitive.long shouldBe ownerLinkId
                        } else {
                            for (path in listOf(folderPath, linksPath)) {
                                val denied = client.get(path) { bearerAuth(memberToken) }
                                denied.status shouldBe HttpStatusCode.NotFound
                                denied.headers
                                    .getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
                                apiErrorCode(denied.bodyAsText()) shouldBe ErrorCode.FOLDER_NOT_FOUND.code
                                denied.bodyAsText() shouldBe
                                    client
                                        .get(path)
                                        .bodyAsText()
                            }
                        }

                        client
                            .get(linksPath) { bearerAuth(ownerToken) }
                            .readContents() shouldBe ownerLinks
                        client
                            .get(actionsPath) { bearerAuth(ownerToken) }
                            .readContents() shouldBe ownerActions
                        client
                            .get(actionsPath) { bearerAuth(memberToken) }
                            .readContents() shouldBe memberActions
                        client
                            .get(actionsPath)
                            .status shouldBe HttpStatusCode.Unauthorized
                        val ownedDetail =
                            client
                                .get(ownedLinkPath) { bearerAuth(memberToken) }
                                .readData()
                        ownedDetail shouldBe beforeOwnedDetail
                        ownedDetail
                            .getValue("id")
                            .jsonPrimitive.long shouldBe memberLinkId
                        ownedDetail
                            .getValue("isOwner")
                            .jsonPrimitive.content shouldBe "true"
                        ownedDetail.getValue("isPublic") shouldBe JsonPrimitive(false)
                        ownedDetail.containsKey("memo") shouldBe true
                        client
                            .get(ownedLinkPath)
                            .status shouldBe HttpStatusCode.NotFound

                        val personalLinks =
                            client
                                .get("/api/links") { bearerAuth(memberToken) }
                                .readContents()
                        val personalActions =
                            client
                                .get("/api/todos") { bearerAuth(memberToken) }
                                .readContents()
                        client
                            .get("/api/actions") { bearerAuth(memberToken) }
                            .readContents() shouldBe personalActions
                        personalLinks.any {
                            it
                                .getValue("id")
                                .jsonPrimitive.long == memberLinkId
                        } shouldBe true
                        personalActions.any {
                            it
                                .getValue("id")
                                .jsonPrimitive.long == memberActionId
                        } shouldBe true
                    }
                }
            } finally {
                ServiceTestEnvironment.start()
                val cleanupUsers = koinGet<UserRepository>()
                koinGet<TransactionRunner>().required { identities.forEach { cleanupUsers.deleteById(it) } }
            }
        }

        "action field names and legacy todo field names are both accepted and both returned on both path families" {
            val config = ServiceTestEnvironment.applicationConfig()
            val users = koinGet<UserRepository>()
            val tx = koinGet<TransactionRunner>()
            val owner =
                tx.required {
                    users
                        .insert(UserFixture.createRandomValidUser())
                        .id!!
                }
            val token =
                JWT
                    .create()
                    .withSubject(owner.toString())
                    .withClaim("role", Role.NORMAL.name)
                    .sign(
                        Algorithm.HMAC256(
                            SecurityConfig
                                .from(config)
                                .jwtSecret,
                        ),
                    )

            fun randomActionTitle(): String = "액션 ${RandomFixture.randomId()}"

            fun titlesOf(element: JsonElement): List<String>? =
                (element as? JsonArray)?.map {
                    it.jsonObject
                        .getValue("title")
                        .jsonPrimitive.content
                }

            fun JsonObject.shouldCarryBothNames(
                name: String,
                legacyName: String,
            ): JsonElement {
                getValue(legacyName) shouldBe getValue(name)
                return getValue(name)
            }

            try {
                testApplication {
                    environment { this.config = config }

                    suspend fun send(
                        method: HttpMethod,
                        path: String,
                        body: String,
                    ): HttpResponse =
                        client.request(path) {
                            this.method = method
                            bearerAuth(token)
                            contentType(ContentType.Application.Json)
                            setBody(body)
                        }

                    suspend fun createLink(actionFields: String): HttpResponse =
                        send(
                            method = HttpMethod.Post,
                            path = "/api/links",
                            body =
                                """{"url":"https://example.test/${RandomFixture.randomId()}",""" +
                                    """"title":"링크 ${RandomFixture.randomId()}","tags":[],"sourceType":"INPUT"$actionFields}""",
                        )

                    suspend fun createdLinkPath(actionFields: String): String =
                        createLink(actionFields).let { created ->
                            created.status shouldBe HttpStatusCode.Created
                            val id =
                                Json
                                    .parseToJsonElement(created.bodyAsText())
                                    .jsonObject
                                    .getValue("data")
                                    .jsonObject
                                    .getValue("id")
                                    .jsonPrimitive.long
                            "/api/links/$id"
                        }

                    suspend fun detailActionTitles(linkPath: String): List<String>? =
                        titlesOf(
                            client
                                .get(linkPath) { bearerAuth(token) }
                                .readData()
                                .shouldCarryBothNames(name = "actions", legacyName = "todos"),
                        )

                    val legacyTitle = randomActionTitle()
                    val newTitle = randomActionTitle()
                    detailActionTitles(createdLinkPath(""","todos":[{"title":"$legacyTitle"}]""")) shouldBe
                        listOf(legacyTitle)
                    detailActionTitles(createdLinkPath(""","actions":[{"title":"$newTitle"}]""")) shouldBe
                        listOf(newTitle)
                    detailActionTitles(
                        createdLinkPath(
                            ""","todos":[{"title":"$legacyTitle"}],"actions":[{"title":"$newTitle"}]""",
                        ),
                    ) shouldBe listOf(newTitle)
                    detailActionTitles(
                        createdLinkPath(""","actions":[],"todos":[{"title":"$legacyTitle"}]"""),
                    ) shouldBe emptyList()
                    detailActionTitles(createdLinkPath("")) shouldBe emptyList()
                    for (rejectedFields in listOf(""","todo":[]""", ""","action":[]""")) {
                        val rejected = createLink(rejectedFields)
                        rejected.status shouldBe HttpStatusCode.BadRequest
                        apiErrorCode(rejected.bodyAsText()) shouldBe ErrorCode.COMMON_BAD_REQUEST.code
                    }

                    val linkPath = createdLinkPath("")

                    suspend fun patchLinkActionTitles(body: String): List<String>? =
                        titlesOf(
                            send(method = HttpMethod.Patch, path = linkPath, body = body)
                                .readData()
                                .shouldCarryBothNames(name = "actions", legacyName = "todos"),
                        )

                    patchLinkActionTitles("""{"todos":[{"title":"$legacyTitle"}]}""") shouldBe listOf(legacyTitle)
                    patchLinkActionTitles("""{"actions":[{"title":"$newTitle"}]}""") shouldBe listOf(newTitle)
                    patchLinkActionTitles("""{"actions":null,"todos":[{"title":"$legacyTitle"}]}""") shouldBe
                        listOf(newTitle)
                    patchLinkActionTitles("""{"todos":[],"actions":[{"title":"$legacyTitle"}]}""") shouldBe
                        listOf(legacyTitle)
                    patchLinkActionTitles("""{"todos":[{"title":"$newTitle"}],"actions":[]}""") shouldBe emptyList()
                    patchLinkActionTitles("{}") shouldBe emptyList()
                    send(method = HttpMethod.Patch, path = linkPath, body = """{"todo":[]}""")
                        .status shouldBe HttpStatusCode.BadRequest

                    for (actionsPath in listOf("$linkPath/todos", "$linkPath/actions")) {
                        suspend fun linkActions(): List<JsonObject> =
                            client
                                .get(actionsPath) { bearerAuth(token) }
                                .readData()
                                .shouldCarryBothNames(name = "actions", legacyName = "todos")
                                .jsonArray
                                .map { it.jsonObject }

                        suspend fun saveLinkActions(body: String): List<String>? =
                            titlesOf(
                                send(method = HttpMethod.Patch, path = actionsPath, body = body)
                                    .readData()
                                    .shouldCarryBothNames(name = "actions", legacyName = "todos"),
                            )

                        val createdByLegacyName = randomActionTitle()
                        val createdByNewName = randomActionTitle()
                        val ignoredLegacyTitle = randomActionTitle()
                        saveLinkActions("""{"todosToCreate":[{"title":"$createdByLegacyName"}]}""") shouldBe
                            listOf(createdByLegacyName)
                        saveLinkActions(
                            """{"todosToCreate":[{"title":"$ignoredLegacyTitle"}],""" +
                                """"actionsToCreate":[{"title":"$createdByNewName"}]}""",
                        ) shouldBe listOf(createdByLegacyName, createdByNewName)
                        val (legacyCreated, newCreated) =
                            linkActions().map {
                                it
                                    .getValue("id")
                                    .jsonPrimitive.long
                            }
                        val updatedByLegacyName = randomActionTitle()
                        val updatedByNewName = randomActionTitle()
                        saveLinkActions(
                            """{"todosToUpdate":[{"id":$legacyCreated,"title":"$updatedByLegacyName"}]}""",
                        ) shouldBe listOf(updatedByLegacyName, createdByNewName)
                        saveLinkActions(
                            """{"todosToUpdate":[{"id":$legacyCreated,"title":"$ignoredLegacyTitle"}],""" +
                                """"actionsToUpdate":[{"id":$newCreated,"title":"$updatedByNewName"}]}""",
                        ) shouldBe listOf(updatedByLegacyName, updatedByNewName)
                        saveLinkActions("""{"todoIdsToDelete":[$legacyCreated],"actionIdsToDelete":[]}""") shouldBe
                            listOf(updatedByLegacyName, updatedByNewName)
                        saveLinkActions("""{"todoIdsToDelete":[$legacyCreated]}""") shouldBe listOf(updatedByNewName)
                        saveLinkActions("""{"actionIdsToDelete":[$newCreated]}""") shouldBe emptyList()
                        saveLinkActions("""{"actionIdsToDelete":null,"todoIdsToDelete":[$newCreated]}""") shouldBe
                            emptyList()
                        for ((body, target) in listOf(
                            """{"todosToCreate":[{"title":" "}]}""" to "todosToCreate[0]",
                            """{"actionsToCreate":[{"title":" "}]}""" to "todosToCreate[0]",
                        )) {
                            val rejected = send(method = HttpMethod.Patch, path = actionsPath, body = body)
                            rejected.status shouldBe HttpStatusCode.BadRequest
                            val error =
                                Json
                                    .parseToJsonElement(rejected.bodyAsText())
                                    .jsonObject
                                    .getValue("error")
                                    .jsonObject
                            error.getValue("code") shouldBe JsonPrimitive(ErrorCode.ACTION_TITLE_BLANK.code)
                            error.getValue("target") shouldBe JsonPrimitive(target)
                        }
                        send(method = HttpMethod.Patch, path = actionsPath, body = """{"todoToCreate":[]}""")
                            .status shouldBe HttpStatusCode.BadRequest
                    }

                    val aiLinkId = linkPath.substringAfterLast("/")
                    for ((fields, expectedCode) in listOf(
                        """"todos":[{"title":"$legacyTitle"}]""" to ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED,
                        """"actions":[{"title":"$newTitle"}]""" to ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED,
                        """"todos":[],"actions":[{"title":"$newTitle"}]""" to
                            ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED,
                        """"todos":[{"title":"$legacyTitle"}],"actions":[]""" to ErrorCode.AI_USER_PROVIDER_NOT_FOUND,
                        """"actions":null,"todos":[{"title":"$legacyTitle"}]""" to ErrorCode.AI_USER_PROVIDER_NOT_FOUND,
                        """"generateTodo":true""" to ErrorCode.AI_USER_PROVIDER_NOT_FOUND,
                        """"generateAction":true""" to ErrorCode.AI_USER_PROVIDER_NOT_FOUND,
                        """"generateTodo":"${RandomFixture.randomId()}"""" to ErrorCode.COMMON_BAD_REQUEST,
                        """"generateAction":"${RandomFixture.randomId()}"""" to ErrorCode.COMMON_BAD_REQUEST,
                        """"generateTodo":"${RandomFixture.randomId()}","generateAction":true""" to
                            ErrorCode.AI_USER_PROVIDER_NOT_FOUND,
                        """"generateTodo":true,"generateAction":"${RandomFixture.randomId()}"""" to
                            ErrorCode.COMMON_BAD_REQUEST,
                        """"generateTodos":true""" to ErrorCode.COMMON_BAD_REQUEST,
                    )) {
                        val requested =
                            send(
                                method = HttpMethod.Put,
                                path = "/api/links/ai",
                                body =
                                    """{"id":$aiLinkId,"url":"https://example.test/${RandomFixture.randomId()}",""" +
                                        """"userProviderId":${RandomFixture.randomId()},""" +
                                        """"modelId":${RandomFixture.randomId()},$fields}""",
                            )
                        apiErrorCode(requested.bodyAsText()) shouldBe expectedCode.code
                    }

                    createdLinkPath(""","actions":[{"title":"$newTitle"}]""")
                    val openCounts = mapOf("open" to 1, "dueSoon" to 0, "overdue" to 0, "completed" to 0)
                    val emptyCounts = openCounts.mapValues { 0 }
                    for ((query, expectedCounts) in listOf(
                        "" to openCounts,
                        "includeActions=true" to openCounts,
                        "includeTodos=true" to openCounts,
                        "includeActions=false" to emptyCounts,
                        "includeTodos=false" to emptyCounts,
                        "includeActions=true&includeTodos=false" to openCounts,
                        "includeActions=false&includeTodos=true" to emptyCounts,
                        "includeActions=true&includeTodos=${RandomFixture.randomId()}" to openCounts,
                    )) {
                        client
                            .get("/api/links?size=1&$query") { bearerAuth(token) }
                            .readContents()
                            .single()
                            .shouldCarryBothNames(name = "actionCounts", legacyName = "todoCounts") shouldBe
                            JsonObject(expectedCounts.mapValues { JsonPrimitive(it.value) })
                    }
                    for (filter in listOf(
                        "includeActions=",
                        "includeActions=True",
                        "includeActions=${RandomFixture.randomId()}",
                        "includeActions=true&includeActions=true",
                        "includeActions=true&includeActions=false",
                        "includeTodos=TRUE",
                    )) {
                        val rejected = client.get("/api/links?$filter") { bearerAuth(token) }
                        rejected.status shouldBe HttpStatusCode.BadRequest
                        apiErrorCode(rejected.bodyAsText()) shouldBe ErrorCode.COMMON_INVALID_FILTER.code
                    }

                    client
                        .get("/api/users/me/home") { bearerAuth(token) }
                        .readData()
                        .shouldCarryBothNames(name = "dueActionCount", legacyName = "dueTodoCount")

                    val api =
                        Json
                            .parseToJsonElement(
                                client
                                    .get("/openapi")
                                    .bodyAsText(),
                            ).jsonObject
                    val listParameters =
                        api
                            .getValue("paths")
                            .jsonObject
                            .getValue("/api/links")
                            .jsonObject
                            .getValue("get")
                            .jsonObject
                            .getValue("parameters")
                            .jsonArray
                            .associateBy {
                                it.jsonObject
                                    .getValue("name")
                                    .jsonPrimitive.content
                            }
                    listParameters
                        .getValue("includeTodos")
                        .isDeprecated() shouldBe true
                    listParameters
                        .getValue("includeActions")
                        .isDeprecated() shouldBe false
                    val schemas =
                        api
                            .getValue("components")
                            .jsonObject
                            .getValue("schemas")
                            .jsonObject

                    fun JsonElement.isDocumentedAsDeprecated(): Boolean =
                        isDeprecated() ||
                            jsonObject["\$ref"]
                                ?.jsonPrimitive
                                ?.content
                                ?.substringAfterLast("/")
                                ?.let {
                                    schemas
                                        .getValue(it)
                                        .isDeprecated()
                                } == true

                    for ((schema, names) in listOf(
                        "link.dto.CreateLinkRequest" to mapOf("actions" to "todos"),
                        "link.dto.PatchLinkRequest" to mapOf("actions" to "todos"),
                        "ai.dto.AiSummaryRequest" to mapOf("actions" to "todos", "generateAction" to "generateTodo"),
                        "action.dto.PatchLinkActionsRequest" to
                            mapOf(
                                "actionsToCreate" to "todosToCreate",
                                "actionsToUpdate" to "todosToUpdate",
                                "actionIdsToDelete" to "todoIdsToDelete",
                            ),
                        "link.dto.GetLinkDetailResponse" to mapOf("actions" to "todos"),
                        "link.dto.GetLinksContentResponse" to mapOf("actionCounts" to "todoCounts"),
                        "link.dto.PatchLinkResponse" to mapOf("actions" to "todos"),
                        "action.dto.LinkActionsResponse" to mapOf("actions" to "todos"),
                        "user.dto.GetMyHomeResponse" to mapOf("dueActionCount" to "dueTodoCount"),
                    )) {
                        val properties =
                            schemas
                                .getValue("com.arcalinki.$schema")
                                .jsonObject
                                .getValue("properties")
                                .jsonObject
                        for ((name, legacyName) in names) {
                            properties
                                .getValue(name)
                                .isDocumentedAsDeprecated() shouldBe false
                            properties
                                .getValue(legacyName)
                                .isDocumentedAsDeprecated() shouldBe true
                        }
                    }
                }
            } finally {
                ServiceTestEnvironment.start()
                val cleanupUsers = koinGet<UserRepository>()
                koinGet<TransactionRunner>().required { cleanupUsers.deleteById(owner) }
            }
        }
    })

private fun apiErrorCode(json: String): String =
    Json
        .parseToJsonElement(json)
        .jsonObject
        .getValue("error")
        .jsonObject
        .getValue("code")
        .jsonPrimitive.content

private suspend fun HttpResponse.readData(): JsonObject {
    status shouldBe HttpStatusCode.OK
    headers.getAll(HttpHeaders.CacheControl) shouldBe listOf("private, no-cache")
    return Json
        .parseToJsonElement(bodyAsText())
        .jsonObject
        .getValue("data")
        .jsonObject
}

private fun JsonElement.isDeprecated(): Boolean =
    jsonObject["deprecated"]
        ?.jsonPrimitive
        ?.boolean ?: false

private suspend fun HttpResponse.readContents(): List<JsonObject> =
    readData().getValue("contents").jsonArray.map {
        it.jsonObject
    }
