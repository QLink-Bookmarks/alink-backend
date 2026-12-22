package com.arcalinki.appversion.route

import com.arcalinki.appversion.dto.AppVersionResponse
import com.arcalinki.common.docs.examples
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.ApiResponse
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
