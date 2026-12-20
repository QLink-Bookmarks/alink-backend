package com.arcalinki.auth.route

import com.arcalinki.auth.domain.JwtPrincipal
import com.arcalinki.auth.dto.ConnectAuthProviderRequest
import com.arcalinki.auth.dto.NativeRefreshTokenRequest
import com.arcalinki.auth.dto.SignInRequest
import com.arcalinki.auth.dto.SignOutRequest
import com.arcalinki.auth.service.ConnectAuthProviderService
import com.arcalinki.auth.service.RefreshNativeAuthTokenService
import com.arcalinki.auth.service.RefreshWebAuthTokenService
import com.arcalinki.auth.service.SignInService
import com.arcalinki.auth.service.SignOutService
import com.arcalinki.common.cookie.REFRESH_TOKEN_COOKIE_NAME
import com.arcalinki.common.cookie.appendRefreshTokenCookie
import com.arcalinki.common.cookie.expireAuthCookies
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.respondError
import com.arcalinki.common.response.respondSuccess
import io.github.smiley4.ktoropenapi.resources.post
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.plugins.csrf.CSRF
import io.ktor.server.request.receive
import io.ktor.server.request.receiveNullable
import io.ktor.server.resources.resource
import io.ktor.server.response.header
import io.ktor.server.routing.Route
import org.koin.ktor.ext.inject
import io.github.smiley4.ktoropenapi.delete as deleteWithoutResource
import io.github.smiley4.ktoropenapi.post as postWithoutResource

const val REFRESH_TOKEN_HEADER_NAME = "refresh_token"
const val CSRF_TOKEN_HEADER_NAME = "csrf_token"

fun Route.authRoutes() {
    adminAuthRoutes()
    val signInService by inject<SignInService>()
    val refreshWebAuthTokenService by inject<RefreshWebAuthTokenService>()
    val refreshNativeAuthTokenService by inject<RefreshNativeAuthTokenService>()
    val signOutService by inject<SignOutService>()
    val connectAuthProviderService by inject<ConnectAuthProviderService>()

    post<AuthResources.Sign>(signInDocs()) {
        val result = signInService.signIn(call.receive<SignInRequest>())

        result.cookie
            ?.let { call.appendRefreshTokenCookie(refreshToken = it.token, maxAge = it.maxAge) }
        call.response
            .header(HttpHeaders.CacheControl, "no-store")
        call.respondSuccess(HttpStatusCode.Created, result.response)
    }

    webRefreshRoute(refreshWebAuthTokenService)

    post<AuthResources.Token.Refresh.Native>(nativeRefreshAuthTokenDocs()) {
        val request = call.receive<NativeRefreshTokenRequest>()
        val response = refreshNativeAuthTokenService.refresh(request.requireRefreshToken())

        call.response
            .header(HttpHeaders.CacheControl, "no-store")
        call.respondSuccess(HttpStatusCode.Created, response)
    }

    signOutRoute(signOutService)

    authenticate {
        post<AuthResources.Connection>(connectAuthProviderDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<ConnectAuthProviderRequest>()

            val response = connectAuthProviderService.connect(principal.userId, request)

            call.respondSuccess(HttpStatusCode.Created, response)
        }
    }
}

private fun Route.signOutRoute(signOutService: SignOutService) {
    authenticate {
        resource<AuthResources.Signout> {
            installCsrfHeaderCheck()

            deleteWithoutResource(signOutDocs()) {
                val principal = call.principal<JwtPrincipal>()!!
                val refreshToken = call.resolveSignOutRefreshToken()

                signOutService.signOut(principal.userId, refreshToken)

                call.expireAuthCookies()
                call.respondSuccess(HttpStatusCode.OK)
            }
        }
    }
}

private suspend fun ApplicationCall.resolveSignOutRefreshToken(): String? =
    request.cookies[REFRESH_TOKEN_COOKIE_NAME]
        ?.takeIf { it.isNotBlank() }
        ?: runCatching { receiveNullable<SignOutRequest>()?.refreshToken }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }

private fun Route.webRefreshRoute(refreshWebAuthTokenService: RefreshWebAuthTokenService) {
    resource<AuthResources.Token.Refresh.Web> {
        installCsrfHeaderCheck()

        postWithoutResource(webRefreshAuthTokenDocs()) {
            val refreshToken =
                call.request.cookies[REFRESH_TOKEN_COOKIE_NAME]
                    ?.takeIf { it.isNotBlank() }
                    ?: call.request.headers[REFRESH_TOKEN_HEADER_NAME]
                        ?.takeIf { it.isNotBlank() }
                    ?: throw BusinessException(ErrorCode.AUTH_REFRESH_TOKEN_MISSING)
            val result = refreshWebAuthTokenService.refresh(refreshToken)

            call.appendRefreshTokenCookie(refreshToken = result.cookie.token, maxAge = result.cookie.maxAge)
            call.response
                .header(HttpHeaders.CacheControl, "no-store")
            call.respondSuccess(HttpStatusCode.Created, result.response)
        }
    }
}

private fun Route.installCsrfHeaderCheck() {
    install(CSRF) {
        checkHeader(CSRF_TOKEN_HEADER_NAME)
        onFailure { reason ->
            respondError(
                errorCode = ErrorCode.AUTH_CSRF_TOKEN_INVALID,
                causeMessage = reason,
            )
        }
    }
}
