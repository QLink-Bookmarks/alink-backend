package com.arcalinki.plugin

import com.arcalinki.auth.domain.JwtPrincipal
import com.arcalinki.auth.domain.Role
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.respondError
import com.arcalinki.config.SecurityConfig
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpHeaders
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.AuthenticationFailedCause
import io.ktor.server.auth.authentication
import io.ktor.server.auth.jwt.jwt
import org.koin.ktor.ext.inject

private const val JWT_REALM = "ARCALINKI-REST"

fun Application.configureSecurity() {
    val config by inject<SecurityConfig>()

    authentication {
        jwt {
            realm = JWT_REALM

            verifier(
                JWT
                    .require(Algorithm.HMAC256(config.jwtSecret))
                    .build(),
            )

            validate { credential ->
                val userId =
                    credential.payload.subject
                        ?.toLongOrNull()
                val role =
                    credential.payload.getClaim("role").asString()?.let { role ->
                        runCatching { Role.valueOf(role) }.getOrNull()
                    }

                if (userId != null && role != null) {
                    JwtPrincipal(userId, role)
                } else {
                    null
                }
            }

            challenge { defaultScheme, realm ->
                val cause =
                    call.authentication.allFailures
                        .firstOrNull()

                call.response.headers.append(
                    HttpHeaders.WWWAuthenticate,
                    "$defaultScheme realm=\"$realm\"",
                )

                val errorCode =
                    when (cause) {
                        is AuthenticationFailedCause.NoCredentials -> ErrorCode.AUTH_ACCESS_TOKEN_MISSING
                        is AuthenticationFailedCause.InvalidCredentials -> ErrorCode.AUTH_ACCESS_TOKEN_INVALID
                        is AuthenticationFailedCause.Error -> ErrorCode.AUTH_WRONG_CREDENTIALS
                        else -> ErrorCode.AUTH_UNEXPECTED_CREDENTIALS
                    }

                call.respondError(
                    errorCode,
                    causeName = cause?.let { it::class.simpleName },
                    causeMessage = (cause as? AuthenticationFailedCause.Error)?.message,
                )
            }
        }
    }
}

internal suspend fun ApplicationCall.respondMissingAccessToken() {
    response.headers
        .append(HttpHeaders.WWWAuthenticate, "Bearer realm=\"$JWT_REALM\"")
    respondError(
        ErrorCode.AUTH_ACCESS_TOKEN_MISSING,
        causeName = AuthenticationFailedCause.NoCredentials::class.simpleName,
    )
}
