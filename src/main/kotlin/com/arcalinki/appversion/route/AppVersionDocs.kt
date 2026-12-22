package com.arcalinki.appversion.route

import com.arcalinki.appversion.dto.AppVersionResponse
import com.arcalinki.appversion.dto.AppVersionsResponse
import com.arcalinki.appversion.dto.PutAppVersionRequest
import com.arcalinki.common.docs.authErrorResponse
import com.arcalinki.common.docs.examples
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.ApiResponse
import com.arcalinki.common.response.EmptySuccessResponse
import com.arcalinki.common.response.ErrorDetail
import io.github.smiley4.ktoropenapi.config.RouteConfig
import io.ktor.http.HttpStatusCode

internal fun getAppVersionDocs(): RouteConfig.() -> Unit =
    {
        summary = "플랫폼별 앱 버전 조회"
        description =
            "로그인 없이 플랫폼, 최신 버전, 최소 지원 버전, 스토어 주소를 조회합니다. " +
            "최소 지원 버전이 없으면 null을 반환합니다."
        request {
            pathParameter<String>("id") {
                description = "플랫폼 이름 (ios, android, extension, 대소문자 무관)"
            }
        }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AppVersionResponse>>() }
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.APP_VERSION_INVALID_PLATFORM) }
            }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.APP_VERSION_NOT_FOUND) }
            }
            code(HttpStatusCode.InternalServerError) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_INTERNAL_SERVER_ERROR) }
            }
        }
    }

internal fun getAppVersionsDocs(): RouteConfig.() -> Unit =
    {
        summary = "관리자 앱 버전 목록 조회"
        description = "등록된 플랫폼의 앱 버전 정보를 반환합니다. 등록된 플랫폼이 없으면 빈 목록을 반환합니다."
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AppVersionsResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.APP_VERSION_ADMIN_REQUIRED) }
            }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.APP_VERSION_ADMIN_USER_NOT_FOUND) }
            }
            code(HttpStatusCode.InternalServerError) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_INTERNAL_SERVER_ERROR) }
            }
        }
    }

internal fun putAppVersionDocs(): RouteConfig.() -> Unit =
    {
        summary = "관리자 앱 버전 저장"
        description = "플랫폼의 앱 버전 정보를 등록하거나 전체 교체합니다. 최소 지원 버전을 생략하거나 null로 보내면 제한을 해제합니다."
        request {
            pathParameter<String>("id") {
                description = "플랫폼 이름 (ios, android, extension, 대소문자 무관)"
            }
            body<PutAppVersionRequest>()
        }
        response {
            code(HttpStatusCode.OK) { body<EmptySuccessResponse>() }
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.APP_VERSION_INVALID_PLATFORM,
                        ErrorCode.APP_VERSION_INVALID_VERSION,
                        ErrorCode.APP_VERSION_MINIMUM_ABOVE_LATEST,
                        ErrorCode.APP_VERSION_INVALID_STORE_URL,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.APP_VERSION_ADMIN_REQUIRED) }
            }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.APP_VERSION_ADMIN_USER_NOT_FOUND) }
            }
            code(HttpStatusCode.InternalServerError) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_INTERNAL_SERVER_ERROR) }
            }
        }
    }
