package com.arcalinki.plugin

import com.arcalinki.di.pluginModule
import com.arcalinki.support.fixture.RandomFixture
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.ktor.client.HttpClient
import io.ktor.client.request.cookie
import io.ktor.client.request.header
import io.ktor.client.request.options
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.install
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.config.mergeWith
import io.ktor.server.config.yaml.YamlConfig
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.runTestApplication
import org.koin.ktor.plugin.KoinIsolated

private const val ADMIN_ORIGIN = "https://admin.archivelink.app"
private const val DEV_EXTENSION_ID = "obnlnmdeecgcafhkdcgkidhgjhmaleik"
private const val DEV_EXTENSION_ORIGIN = "chrome-extension://$DEV_EXTENSION_ID"
private const val STORE_EXTENSION_ID = "nmicmlalhjbheafhedlocfdkebgemkjh"
private const val STORE_EXTENSION_ORIGIN = "chrome-extension://$STORE_EXTENSION_ID"
private const val WEB_REFRESH_PATH = "/api/auth/token/refresh/web"

class HttpCorsTest :
    BehaviorSpec({
        mapOf(
            "dev" to "https://dev.archivelink.app",
            "prod" to "https://archivelink.app",
        ).forEach { (profile, existingOrigin) ->
            Given("$profile 프로필의 기존 웹 CORS 설정") {
                val config = profileConfig(profile)

                When("관리자 웹 출처가 preflight를 보내면") {
                    val response = preflight(config = config, origin = ADMIN_ORIGIN)

                    Then("그 출처와 자격 증명을 허용한다") {
                        response.status shouldBe HttpStatusCode.OK
                        response.headers[HttpHeaders.AccessControlAllowOrigin] shouldBe ADMIN_ORIGIN
                        response.headers[HttpHeaders.AccessControlAllowCredentials] shouldBe "true"
                    }
                }

                When("기존 허용 출처가 preflight를 보내면") {
                    val response = preflight(config = config, origin = existingOrigin)

                    Then("그 출처를 그대로 허용한다") {
                        response.status shouldBe HttpStatusCode.OK
                        response.headers[HttpHeaders.AccessControlAllowOrigin] shouldBe existingOrigin
                    }
                }

                When("허용 목록에 없는 출처가 preflight를 보내면") {
                    val response = preflight(config = config, origin = unlistedOrigin())

                    Then("거절한다") {
                        response.status shouldBe HttpStatusCode.Forbidden
                        response.headers[HttpHeaders.AccessControlAllowOrigin]
                            .shouldBeNull()
                    }
                }
            }
        }

        Given("dev 프로필의 CORS 설정") {
            val config = profileConfig("dev")

            When("개발용 익스텐션 출처가 preflight를 보내면") {
                val response = preflight(config = config, origin = DEV_EXTENSION_ORIGIN)

                Then("그 출처와 자격 증명을 허용한다") {
                    response.status shouldBe HttpStatusCode.OK
                    response.headers[HttpHeaders.AccessControlAllowOrigin] shouldBe DEV_EXTENSION_ORIGIN
                    response.headers[HttpHeaders.AccessControlAllowCredentials] shouldBe "true"
                }
            }

            When("개발용 익스텐션 출처가 로그아웃용 DELETE preflight를 보내면") {
                val response =
                    preflight(
                        config = config,
                        origin = DEV_EXTENSION_ORIGIN,
                        method = HttpMethod.Delete,
                        requestHeaders = "csrf_token, Alink-Requester, Authorization",
                    )

                Then("그 출처와 자격 증명을 허용한다") {
                    response.status shouldBe HttpStatusCode.OK
                    response.headers[HttpHeaders.AccessControlAllowOrigin] shouldBe DEV_EXTENSION_ORIGIN
                    response.headers[HttpHeaders.AccessControlAllowCredentials] shouldBe "true"
                }
            }

            When("개발용 익스텐션 출처가 쿠키를 실은 POST를 보내면") {
                val response =
                    corsResponse(config) { client ->
                        client.post(WEB_REFRESH_PATH) {
                            header(HttpHeaders.Origin, DEV_EXTENSION_ORIGIN)
                            header("csrf_token", RandomFixture.randomUuid())
                            header("Alink-Requester", "extension")
                            cookie("refresh_token", RandomFixture.randomUuid())
                        }
                    }

                Then("그 출처와 자격 증명 허용을 돌려준다") {
                    response.status shouldBe HttpStatusCode.NoContent
                    response.headers[HttpHeaders.AccessControlAllowOrigin] shouldBe DEV_EXTENSION_ORIGIN
                    response.headers[HttpHeaders.AccessControlAllowCredentials] shouldBe "true"
                }
            }

            mapOf(
                "목록에 없는 익스텐션 id" to "chrome-extension://aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                "와일드카드 익스텐션" to "chrome-extension://*",
                "HTTPS 스킴의 개발용 익스텐션 id" to "https://$DEV_EXTENSION_ID",
            ).forEach { (originDescription, origin) ->
                When("$originDescription 출처가 preflight를 보내면") {
                    val response = preflight(config = config, origin = origin)

                    Then("거절한다") {
                        response.status shouldBe HttpStatusCode.Forbidden
                        response.headers[HttpHeaders.AccessControlAllowOrigin]
                            .shouldBeNull()
                    }
                }
            }
        }

        Given("prod 프로필의 CORS 설정") {
            val config = profileConfig("prod")

            When("스토어 익스텐션 출처가 로그아웃용 DELETE preflight를 보내면") {
                val response =
                    preflight(
                        config = config,
                        origin = STORE_EXTENSION_ORIGIN,
                        method = HttpMethod.Delete,
                        requestHeaders = "csrf_token, Alink-Requester, Authorization",
                    )

                Then("그 출처와 자격 증명을 허용한다") {
                    response.status shouldBe HttpStatusCode.OK
                    response.headers[HttpHeaders.AccessControlAllowOrigin] shouldBe STORE_EXTENSION_ORIGIN
                    response.headers[HttpHeaders.AccessControlAllowCredentials] shouldBe "true"
                }
            }

            When("스토어 익스텐션 출처가 쿠키를 실은 POST를 보내면") {
                val response =
                    corsResponse(config) { client ->
                        client.post(WEB_REFRESH_PATH) {
                            header(HttpHeaders.Origin, STORE_EXTENSION_ORIGIN)
                            header("csrf_token", RandomFixture.randomUuid())
                            header("Alink-Requester", "extension")
                            cookie("refresh_token", RandomFixture.randomUuid())
                        }
                    }

                Then("그 출처와 자격 증명 허용을 돌려준다") {
                    response.status shouldBe HttpStatusCode.NoContent
                    response.headers[HttpHeaders.AccessControlAllowOrigin] shouldBe STORE_EXTENSION_ORIGIN
                    response.headers[HttpHeaders.AccessControlAllowCredentials] shouldBe "true"
                }
            }

            When("개발용 익스텐션 출처가 preflight를 보내면") {
                val response = preflight(config = config, origin = DEV_EXTENSION_ORIGIN)

                Then("거절한다") {
                    response.status shouldBe HttpStatusCode.Forbidden
                    response.headers[HttpHeaders.AccessControlAllowOrigin]
                        .shouldBeNull()
                }
            }

            mapOf(
                "목록에 없는 익스텐션 id" to "chrome-extension://aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                "와일드카드 익스텐션" to "chrome-extension://*",
                "HTTPS 스킴의 스토어 익스텐션 id" to "https://$STORE_EXTENSION_ID",
            ).forEach { (originDescription, origin) ->
                When("$originDescription 출처가 preflight를 보내면") {
                    val response = preflight(config = config, origin = origin)

                    Then("거절한다") {
                        response.status shouldBe HttpStatusCode.Forbidden
                        response.headers[HttpHeaders.AccessControlAllowOrigin]
                            .shouldBeNull()
                    }
                }
            }
        }

        Given("익스텐션 id 설정 키가 없는 제한된 CORS 설정") {
            val config = baseConfig().mergeWith(MapApplicationConfig("http.cors.anyHost" to "false"))
            val existingOrigin = "http://localhost:8081"

            When("개발용 익스텐션 출처와 기존 출처가 각각 preflight를 보내면") {
                val extensionResponse = preflight(config = config, origin = DEV_EXTENSION_ORIGIN)
                val existingResponse = preflight(config = config, origin = existingOrigin)

                Then("익스텐션 출처를 거절하고 기존 출처를 그대로 허용한다") {
                    extensionResponse.status shouldBe HttpStatusCode.Forbidden
                    extensionResponse.headers[HttpHeaders.AccessControlAllowOrigin]
                        .shouldBeNull()
                    existingResponse.status shouldBe HttpStatusCode.OK
                    existingResponse.headers[HttpHeaders.AccessControlAllowOrigin] shouldBe existingOrigin
                }
            }
        }
    })

private fun unlistedOrigin(): String = "https://cors-${RandomFixture.randomId()}.example.com"

private suspend fun preflight(
    config: ApplicationConfig,
    origin: String,
    method: HttpMethod = HttpMethod.Post,
    requestHeaders: String = "csrf_token, Alink-Requester, Authorization, Content-Type",
): HttpResponse =
    corsResponse(config) { client ->
        client.options("/") {
            header(HttpHeaders.Origin, origin)
            header(HttpHeaders.AccessControlRequestMethod, method.value)
            header(HttpHeaders.AccessControlRequestHeaders, requestHeaders)
        }
    }

private suspend fun corsResponse(
    config: ApplicationConfig,
    request: suspend (HttpClient) -> HttpResponse,
): HttpResponse {
    lateinit var response: HttpResponse
    runTestApplication {
        application {
            install(KoinIsolated) {
                modules(pluginModule(config))
            }
            configureHttp()
            routing {
                post(WEB_REFRESH_PATH) {
                    call.respond(HttpStatusCode.NoContent)
                }
            }
        }
        response = request(client)
    }
    return response
}

private fun baseConfig() = requireNotNull(YamlConfig("application.yaml"))

private fun profileConfig(profile: String) =
    baseConfig().mergeWith(requireNotNull(YamlConfig("application-$profile.yaml")))
