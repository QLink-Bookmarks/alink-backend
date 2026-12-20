package com.arcalinki.auth.route

import com.arcalinki.auth.dto.AuthTokenResponse
import com.arcalinki.auth.dto.ConnectAuthProviderRequest
import com.arcalinki.auth.dto.ConnectAuthProviderResponse
import com.arcalinki.auth.dto.NativeRefreshTokenRequest
import com.arcalinki.auth.dto.SignInRequest
import com.arcalinki.auth.dto.SignInResponse
import com.arcalinki.auth.dto.SignOutRequest
import com.arcalinki.auth.dto.WebAuthTokenResponse
import com.arcalinki.common.docs.authErrorResponse
import com.arcalinki.common.docs.examples
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.ApiResponse
import com.arcalinki.common.response.ErrorDetail
import io.github.smiley4.ktoropenapi.config.RouteConfig
import io.ktor.http.HttpStatusCode

internal fun signInDocs(): RouteConfig.() -> Unit =
    {
        summary = "인증 API"
        request { body<SignInRequest>() }
        response {
            code(HttpStatusCode.Created) {
                description =
                    "인증 성공. WEB은 refreshToken이 null이고 refresh_token 쿠키(Max-Age는 refresh token 만료까지 남은 초)로 내려간다"
                body<ApiResponse<SignInResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "지원하지 않는 인증 제공자"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.AUTH_PROVIDER_NOT_SUPPORTED)
                }
            }
            code(HttpStatusCode.UnprocessableEntity) {
                description = "외부 인증 제공자 요청 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.AUTH_PROVIDER_COMMUNICATION_FAILED, ErrorCode.AUTH_PROVIDER_TOKEN_INVALID)
                }
            }
            code(HttpStatusCode.InternalServerError) {
                description = "가입 가이드 저장 정보 오류"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.AUTH_SIGN_IN_FOLDER_ID_REQUIRED, ErrorCode.AUTH_SIGN_IN_LINK_ID_REQUIRED)
                }
            }
        }
    }

internal fun connectAuthProviderDocs(): RouteConfig.() -> Unit =
    {
        summary = "소셜 인증 정보 연동 API"
        request { body<ConnectAuthProviderRequest>() }
        response {
            code(HttpStatusCode.Created) {
                description = "인증 제공자 연동 성공"
                body<ApiResponse<ConnectAuthProviderResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "지원하지 않는 인증 제공자"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.AUTH_PROVIDER_NOT_SUPPORTED)
                }
            }
            authErrorResponse()
            code(HttpStatusCode.NotFound) {
                description = "로그인 사용자 없음"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.USER_NOT_FOUND)
                }
            }
            code(HttpStatusCode.Conflict) {
                description = "이미 연동된 인증 제공자이거나 다른 계정에 연동된 소셜 계정"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.AUTH_PROVIDER_ALREADY_CONNECTED,
                        ErrorCode.AUTH_PROVIDER_ALREADY_LINKED,
                    )
                }
            }
            code(HttpStatusCode.UnprocessableEntity) {
                description = "외부 인증 제공자 요청 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.AUTH_PROVIDER_COMMUNICATION_FAILED, ErrorCode.AUTH_PROVIDER_TOKEN_INVALID)
                }
            }
        }
    }

internal fun webRefreshAuthTokenDocs(): RouteConfig.() -> Unit =
    {
        summary = "웹 토큰 갱신 API"
        response {
            code(HttpStatusCode.Created) {
                description = "토큰 갱신 성공. 회전된 refresh token은 refresh_token 쿠키(Max-Age는 refresh token 만료까지 남은 초)로만 내려간다"
                body<ApiResponse<WebAuthTokenResponse>>()
            }
            code(HttpStatusCode.Unauthorized) {
                description = "refresh token 인증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.AUTH_REFRESH_TOKEN_MISSING,
                        ErrorCode.AUTH_REFRESH_TOKEN_INVALID,
                        ErrorCode.AUTH_REFRESH_TOKEN_REUSED,
                    )
                }
            }
            code(HttpStatusCode.Forbidden) {
                description = "CSRF token 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.AUTH_CSRF_TOKEN_INVALID)
                }
            }
        }
    }

internal fun signOutDocs(): RouteConfig.() -> Unit =
    {
        summary = "로그아웃 API"
        request { body<SignOutRequest>() }
        response {
            code(HttpStatusCode.OK) {
                description = "로그아웃 성공"
                body<ApiResponse<Unit>>()
            }
            code(HttpStatusCode.NotFound) {
                description = "로그인 사용자 없음"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.USER_NOT_FOUND)
                }
            }
            code(HttpStatusCode.Forbidden) {
                description = "CSRF token 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.AUTH_CSRF_TOKEN_INVALID)
                }
            }
        }
    }

internal fun nativeRefreshAuthTokenDocs(): RouteConfig.() -> Unit =
    {
        summary = "네이티브 토큰 갱신 API"
        request { body<NativeRefreshTokenRequest>() }
        response {
            code(HttpStatusCode.Created) {
                description = "토큰 갱신 성공"
                body<ApiResponse<AuthTokenResponse>>()
            }
            code(HttpStatusCode.Unauthorized) {
                description = "refresh token 인증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.AUTH_REFRESH_TOKEN_MISSING,
                        ErrorCode.AUTH_REFRESH_TOKEN_INVALID,
                        ErrorCode.AUTH_REFRESH_TOKEN_REUSED,
                    )
                }
            }
        }
    }
