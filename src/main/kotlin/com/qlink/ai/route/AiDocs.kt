package com.qlink.ai.route

import com.qlink.ai.dto.AiCommonPromptVariablesResponse
import com.qlink.ai.dto.AiDailyUsageResponse
import com.qlink.ai.dto.AiDailyUsagesResponse
import com.qlink.ai.dto.AiPromptSpecResponse
import com.qlink.ai.dto.AiPromptSpecsResponse
import com.qlink.ai.dto.AiProviderDetailResponse
import com.qlink.ai.dto.AiProviderModelsResponse
import com.qlink.ai.dto.AiProviderResponse
import com.qlink.ai.dto.AiSharedKeyResponse
import com.qlink.ai.dto.CreateAiProviderRequest
import com.qlink.ai.dto.CreateAiResourceResponse
import com.qlink.ai.dto.CreateAvailableModelRequest
import com.qlink.ai.dto.PutAiSharedKeyRequest
import com.qlink.ai.dto.PutAiSharedKeyResponse
import com.qlink.ai.dto.PutAiUserProviderRequest
import com.qlink.ai.dto.PutAiUserProviderResponse
import com.qlink.ai.dto.UpdateAiActiveRequest
import com.qlink.ai.dto.UpdateAiActiveResponse
import com.qlink.ai.dto.UpdateAiCommonPromptVariablesRequest
import com.qlink.ai.dto.UpdateAiPromptSpecRequest
import com.qlink.ai.dto.UpdateAiProviderRequest
import com.qlink.ai.dto.UpdateAiProviderResponse
import com.qlink.ai.dto.UpdateAvailableModelRequest
import com.qlink.ai.dto.UpdateAvailableModelResponse
import com.qlink.common.docs.authErrorResponse
import com.qlink.common.docs.examples
import com.qlink.common.error.ErrorCode
import com.qlink.common.response.ApiResponse
import com.qlink.common.response.ErrorDetail
import io.github.smiley4.ktoropenapi.config.RouteConfig
import io.ktor.http.HttpStatusCode

internal fun getAiProvidersDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI Provider 목록 조회 API"
        description = "활성 제공자를 조회합니다. includesInactive=true는 현재 관리자 권한이 필요합니다."
        request { queryParameter<Boolean>("includesInactive") { description = "비활성 포함 여부 (기본 false)" } }
        response {
            code(HttpStatusCode.OK) {
                description = "AI Provider 목록 조회 성공"
                body<ApiResponse<List<AiProviderResponse>>>()
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND) } }
        }
    }

internal fun getAiPromptSpecsDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 제공자 종류별 프롬프트 설정 조회"
        description = "등록된 제공자 종류의 프롬프트와 출력 schema를 조회합니다. 비활성 제공자도 포함합니다."
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AiPromptSpecsResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND) } }
        }
    }

internal fun updateAiPromptSpecDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 제공자 종류별 프롬프트 설정 저장"
        description = "프롬프트, 추가 변수와 출력 schema 전체를 교체합니다. 추가 변수는 요청 순서대로 저장합니다."
        request {
            pathParameter<Long>("id") { description = "프롬프트 설정 ID" }
            body<UpdateAiPromptSpecRequest>()
        }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AiPromptSpecResponse>>() }
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_BLANK,
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_OVER_MAX,
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_OVER_MAX,
                        ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX,
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_INVALID,
                        ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX,
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE,
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_RESERVED,
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_SERVER_VARIABLE,
                        ErrorCode.AI_PROMPT_SPEC_SYSTEM_PROMPT_UNKNOWN_VARIABLE,
                        ErrorCode.AI_PROMPT_SPEC_USER_PROMPT_UNKNOWN_VARIABLE,
                        ErrorCode.AI_PROMPT_SPEC_REQUIRED_VARIABLE_MISSING,
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_OVER_MAX,
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_INVALID_JSON,
                        ErrorCode.AI_PROMPT_SPEC_OUTPUT_SCHEMA_FIELD_MISSING,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND, ErrorCode.AI_ADMIN_PROMPT_SPEC_NOT_FOUND) }
            }
            code(HttpStatusCode.InternalServerError) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_INTERNAL_SERVER_ERROR) } }
        }
    }

internal fun getAiCommonPromptVariablesDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 공통 프롬프트 변수 조회"
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AiCommonPromptVariablesResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND) } }
            code(HttpStatusCode.InternalServerError) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_INTERNAL_SERVER_ERROR) } }
        }
    }

internal fun updateAiCommonPromptVariablesDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 공통 프롬프트 변수 저장"
        description = "공통 변수 전체를 요청 순서대로 교체합니다. 프롬프트가 참조하는 이름은 삭제하거나 바꿀 수 없어요."
        request { body<UpdateAiCommonPromptVariablesRequest>() }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AiCommonPromptVariablesResponse>>() }
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.AI_PROMPT_VARIABLE_COUNT_OVER_MAX,
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_INVALID,
                        ErrorCode.AI_PROMPT_VARIABLE_VALUE_OVER_MAX,
                        ErrorCode.AI_PROMPT_VARIABLE_NAME_DUPLICATE,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND) } }
            code(HttpStatusCode.UnprocessableEntity) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_COMMON_PROMPT_VARIABLE_IN_USE) }
            }
            code(HttpStatusCode.InternalServerError) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_INTERNAL_SERVER_ERROR) } }
        }
    }

internal fun getAiProviderModelsDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI Provider 설정 조회 API"
        description =
            "isMine=true 면 로그인 사용자의 AI Provider 설정을 조회하고, " +
            "isMine=false 면 인증 없이 AI Provider별 사용 가능 모델을 조회합니다."
        request {
            queryParameter<Boolean>("isMine") { description = "로그인 사용자 설정 조회 여부 (기본값 false)" }
        }
        response {
            code(HttpStatusCode.OK) {
                description = "AI Provider 설정 조회 성공"
                body<ApiResponse<List<AiProviderModelsResponse>>>()
            }
            authErrorResponse()
            code(HttpStatusCode.NotFound) {
                description = "로그인 사용자 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.USER_NOT_FOUND)
                }
            }
        }
    }

internal fun putAiUserProviderDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI API Key 등록 API"
        request { body<PutAiUserProviderRequest>() }
        response {
            code(HttpStatusCode.Created) {
                description = "AI API Key 등록 성공"
                body<ApiResponse<PutAiUserProviderResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "AI API Key 등록 요청 또는 API Key 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.AI_PROVIDER_NOT_SUPPORTED,
                        ErrorCode.AI_API_KEY_INVALID,
                        ErrorCode.AI_PROVIDER_BASE_URL_INVALID,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_VENDOR_PERMISSION_DENIED) }
            }
            code(HttpStatusCode.TooManyRequests) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_VENDOR_RATE_LIMITED, ErrorCode.AI_VENDOR_QUOTA_EXHAUSTED) }
            }
            code(HttpStatusCode.InternalServerError) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_INTERNAL_SERVER_ERROR) }
            }
            code(HttpStatusCode.NotFound) {
                description = "AI API Key 등록 대상 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.USER_NOT_FOUND,
                        ErrorCode.AI_PROVIDER_NOT_FOUND,
                    )
                }
            }
            code(HttpStatusCode.UnprocessableEntity) {
                description = "AI 제공자 비활성 또는 서비스 일시적 사용 불가"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.AI_PROVIDER_INACTIVE,
                        ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE,
                        ErrorCode.AI_VENDOR_REQUEST_REJECTED,
                    )
                }
            }
        }
    }

internal fun getAiProviderDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 제공자 상세 조회 (현재 DB 관리자 권한 필요)"
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AiProviderDetailResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND, ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND) }
            }
        }
    }

internal fun getAiSharedKeyDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 제공자 공용 키 조회 (현재 DB 관리자 권한 필요)"
        description = "등록된 키의 끝 네 글자를 반환합니다. 등록된 키가 없으면 null을 반환합니다."
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AiSharedKeyResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND, ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND) }
            }
            code(HttpStatusCode.InternalServerError) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_API_KEY_MISSING) } }
        }
    }

internal fun putAiSharedKeyDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 제공자 공용 키 등록 및 교체 (현재 DB 관리자 권한 필요)"
        request { body<PutAiSharedKeyRequest>() }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<PutAiSharedKeyResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.AI_PROVIDER_NOT_SUPPORTED,
                        ErrorCode.AI_API_KEY_INVALID,
                        ErrorCode.AI_PROVIDER_BASE_URL_INVALID,
                    )
                }
            }
            code(HttpStatusCode.Forbidden) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED, ErrorCode.AI_VENDOR_PERMISSION_DENIED) }
            }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND, ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND) }
            }
            code(HttpStatusCode.Conflict) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_SHARED_KEY_PERSONAL_CONFLICT) } }
            code(HttpStatusCode.UnprocessableEntity) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_VENDOR_TEMPORARY_UNAVAILABLE, ErrorCode.AI_VENDOR_REQUEST_REJECTED) }
            }
            code(HttpStatusCode.TooManyRequests) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_VENDOR_RATE_LIMITED, ErrorCode.AI_VENDOR_QUOTA_EXHAUSTED) }
            }
            code(HttpStatusCode.InternalServerError) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_INTERNAL_SERVER_ERROR) }
            }
        }
    }

internal fun getAiDailyUsageDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 공용 키 일일 사용량 조회 (현재 DB 관리자 권한 필요)"
        description = "지정한 UTC 날짜의 공용 키 사용량을 제공자와 모델별로 합산합니다."
        request {
            queryParameter<String>("date") {
                description = "UTC 날짜 (YYYY-MM-DD)"
                required = true
            }
        }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AiDailyUsageResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.BadRequest) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_BAD_REQUEST) } }
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND) } }
        }
    }

internal fun getAiDailyUsagesDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 공용 키 기간별 사용량 조회 (현재 DB 관리자 권한 필요)"
        description = "양 끝을 포함한 최대 366일의 UTC 구간에서 공용 키 사용량을 날짜와 모델별로 합산합니다."
        request {
            queryParameter<String>("startDate") {
                description = "시작 UTC 날짜 (YYYY-MM-DD)"
                required = true
            }
            queryParameter<String>("endDate") {
                description = "종료 UTC 날짜 (YYYY-MM-DD)"
                required = true
            }
        }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<AiDailyUsagesResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.COMMON_BAD_REQUEST, ErrorCode.AI_USAGE_PERIOD_INVERTED, ErrorCode.AI_USAGE_PERIOD_OVER_MAX)
                }
            }
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND) } }
        }
    }

internal fun createAiProviderDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 제공자 추가 (현재 DB 관리자 권한 필요)"
        request { body<CreateAiProviderRequest>() }
        response {
            code(HttpStatusCode.Created) { body<ApiResponse<CreateAiResourceResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.BadRequest) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_PROVIDER_BASE_URL_INVALID) } }
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND) } }
            code(HttpStatusCode.Conflict) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_PROVIDER_DUPLICATE_TYPE) } }
        }
    }

internal fun updateAiProviderDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 제공자 주소 수정 (현재 DB 관리자 권한 필요)"
        request { body<UpdateAiProviderRequest>() }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<UpdateAiProviderResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.BadRequest) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_PROVIDER_BASE_URL_INVALID) } }
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND, ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND) }
            }
        }
    }

internal fun updateAiProviderActiveDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 제공자 활성 상태 변경 (현재 DB 관리자 권한 필요)"
        request { body<UpdateAiActiveRequest>() }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<UpdateAiActiveResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND, ErrorCode.AI_ADMIN_PROVIDER_NOT_FOUND) }
            }
            code(HttpStatusCode.UnprocessableEntity) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_PROVIDER_CLIENT_MISSING) } }
        }
    }

internal fun createAvailableModelDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 모델 추가 (현재 DB 관리자 권한 필요)"
        request { body<CreateAvailableModelRequest>() }
        response {
            code(HttpStatusCode.Created) { body<ApiResponse<CreateAiResourceResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.AI_MODEL_NAME_BLANK,
                        ErrorCode.AI_MODEL_NAME_OVER_MAX,
                        ErrorCode.AI_MODEL_NAME_INVALID,
                        ErrorCode.AI_MODEL_PRIORITY_NOT_POSITIVE,
                        ErrorCode.AI_MODEL_LIMIT_NOT_POSITIVE,
                    )
                }
            }
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND, ErrorCode.AI_ADMIN_MODEL_PROVIDER_NOT_FOUND) }
            }
            code(HttpStatusCode.Conflict) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_MODEL_DUPLICATE) } }
        }
    }

internal fun updateAvailableModelDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 모델 설정 수정 (현재 DB 관리자 권한 필요)"
        request { body<UpdateAvailableModelRequest>() }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<UpdateAvailableModelResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_MODEL_PRIORITY_NOT_POSITIVE, ErrorCode.AI_MODEL_LIMIT_NOT_POSITIVE) }
            }
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND, ErrorCode.AI_ADMIN_MODEL_NOT_FOUND) }
            }
        }
    }

internal fun updateAvailableModelActiveDocs(): RouteConfig.() -> Unit =
    {
        summary = "AI 모델 활성 상태 변경 (현재 DB 관리자 권한 필요)"
        request { body<UpdateAiActiveRequest>() }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<UpdateAiActiveResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_REQUIRED) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.AI_ADMIN_USER_NOT_FOUND, ErrorCode.AI_ADMIN_MODEL_NOT_FOUND) }
            }
        }
    }
