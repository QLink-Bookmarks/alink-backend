package com.arcalinki.action.route

import com.arcalinki.action.dto.CompleteActionRequest
import com.arcalinki.action.dto.CompleteActionResponse
import com.arcalinki.action.dto.CreateActionRequest
import com.arcalinki.action.dto.CreateActionResponse
import com.arcalinki.action.dto.GetActionCountsResponse
import com.arcalinki.action.dto.GetActionsContentResponse
import com.arcalinki.action.dto.PatchActionRequest
import com.arcalinki.action.dto.PatchActionResponse
import com.arcalinki.action.dto.UpdateActionRequest
import com.arcalinki.action.dto.UpdateActionResponse
import com.arcalinki.common.docs.authErrorResponse
import com.arcalinki.common.docs.examples
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.ApiResponse
import com.arcalinki.common.response.EmptySuccessResponse
import com.arcalinki.common.response.ErrorDetail
import com.arcalinki.common.scroll.ScrollResponse
import io.github.smiley4.ktoropenapi.config.RouteConfig
import io.ktor.http.HttpStatusCode

internal fun getActionsDocs(): RouteConfig.() -> Unit =
    {
        summary = "액션 목록 조회 API"
        description =
            "같은 정렬 값이면 id를 같은 방향으로 이어 정렬해요. " +
            "reminder_at 정렬에서 알림 없는 액션, completed_at 정렬에서 미완료 액션은 방향과 무관하게 맨 뒤예요. " +
            "status는 isCompleted·reminderAt과 함께 쓸 수 없어요."
        request {
            queryParameter<String?>("query") {
                description =
                    "액션 제목에 연속해서 포함되는 검색어예요. 대소문자를 구분하지 않고 %, _ 같은 문자도 입력한 그대로 찾아요. " +
                    "양끝 공백을 제거한 검색어가 비어 있으면 제목 조건 없이 조회해요."
            }
            queryParameter<String?>("status") {
                description = "상태 필터 (active: 미완료이면서 기간지남 아님 / overdue: 미완료이면서 알림 시각 지남 / completed: 완료)"
            }
            queryParameter<String?>("orderKey") {
                description =
                    "정렬 기준 (reminder_at: 기본 asc / created_at: 만든 순서(id), 기본 desc / completed_at: 기본 desc), 기본값: created_at"
            }
            queryParameter<String?>("order") {
                description = "정렬 방향 (asc / desc). orderKey가 없을 때만 기존 latest(= created_at desc)도 받아요"
            }
            queryParameter<String?>("cursor") { description = "페이지네이션 커서" }
            queryParameter<Int>("size") { description = "페이지 크기, 기본값: 50" }
            queryParameter<Boolean?>("isCompleted") { description = "완료 여부 필터" }
            queryParameter<String?>("reminderAt") {
                description = "알림 필터 (overdue / upcoming / due). due는 조회 시각부터 24시간 뒤보다 이른 미완료 액션이에요."
            }
        }
        response {
            code(HttpStatusCode.OK) {
                description = "액션 목록 조회 성공"
                body<ApiResponse<ScrollResponse<GetActionsContentResponse>>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "액션 목록 조회 요청이 올바르지 않음"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.COMMON_INVALID_SORT_ORDER,
                        ErrorCode.COMMON_INVALID_FILTER,
                        ErrorCode.COMMON_CURSOR_MALFORMED,
                        ErrorCode.COMMON_CURSOR_ORDER_MISMATCH,
                        ErrorCode.COMMON_CURSOR_FIELD_MISSING,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.NotFound) {
                description = "액션 목록 조회에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.ACTION_OWNER_NOT_FOUND)
                }
            }
            code(HttpStatusCode.InternalServerError) {
                description = "액션 목록 조회 중 서버 오류"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.COMMON_INTERNAL_SERVER_ERROR)
                }
            }
        }
    }

internal fun getActionCountsDocs(): RouteConfig.() -> Unit =
    {
        summary = "액션 상태별 개수 조회 API"
        description = "내 액션 전체를 같은 시각 기준으로 세요. all은 active, overdue, completed의 합이에요."
        response {
            code(HttpStatusCode.OK) {
                description = "액션 상태별 개수 조회 성공"
                body<ApiResponse<GetActionCountsResponse>>()
            }
            authErrorResponse()
            code(HttpStatusCode.NotFound) {
                description = "액션 상태별 개수 조회에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.ACTION_OWNER_NOT_FOUND)
                }
            }
        }
    }

internal fun createActionDocs(): RouteConfig.() -> Unit =
    {
        summary = "액션 생성 API"
        request { body<CreateActionRequest>() }
        response {
            code(HttpStatusCode.Created) {
                description = "액션 생성 성공"
                body<ApiResponse<CreateActionResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "액션 생성 요청 유효성 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.ACTION_TITLE_BLANK,
                        ErrorCode.ACTION_TITLE_OVER_MAX,
                        ErrorCode.ACTION_REPEAT_FIELDS_INCOMPLETE,
                        ErrorCode.ACTION_REPEAT_DAYS_EMPTY,
                        ErrorCode.ACTION_REPEAT_TIME_INVALID,
                        ErrorCode.ACTION_REPEAT_TIMEZONE_INVALID,
                        ErrorCode.ACTION_REMINDER_AT_INVALID,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "액션 생성 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_DIFFERENT_OWNER)
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "액션 생성에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.ACTION_OWNER_NOT_FOUND,
                        ErrorCode.ACTION_LINK_NOT_FOUND,
                    )
                }
            }
        }
    }

internal fun completeActionDocs(): RouteConfig.() -> Unit =
    {
        summary = "액션 완료 상태 변경 API"
        description = "완료 시각은 completedAt과 기존 completeAt에 같은 값으로 반환해요."
        request {
            pathParameter<Long>("id") { description = "액션 ID" }
            body<CompleteActionRequest>()
        }
        response {
            code(HttpStatusCode.OK) {
                description = "액션 완료 상태 변경 성공"
                body<ApiResponse<CompleteActionResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_BAD_REQUEST) }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "액션 완료 상태 변경 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.ACTION_DIFFERENT_OWNER)
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "액션 완료 상태 변경에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.ACTION_OWNER_NOT_FOUND,
                        ErrorCode.ACTION_NOT_FOUND,
                    )
                }
            }
        }
    }

internal fun updateActionDocs(): RouteConfig.() -> Unit =
    {
        summary = "액션 수정 API"
        request {
            pathParameter<Long>("id") { description = "액션 ID" }
            body<UpdateActionRequest>()
        }
        response {
            code(HttpStatusCode.OK) {
                description = "액션 수정 성공"
                body<ApiResponse<UpdateActionResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "액션 수정 요청 유효성 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.ACTION_TITLE_BLANK,
                        ErrorCode.ACTION_TITLE_OVER_MAX,
                        ErrorCode.ACTION_REPEAT_FIELDS_INCOMPLETE,
                        ErrorCode.ACTION_REPEAT_DAYS_EMPTY,
                        ErrorCode.ACTION_REPEAT_TIME_INVALID,
                        ErrorCode.ACTION_REPEAT_TIMEZONE_INVALID,
                        ErrorCode.ACTION_REMINDER_AT_INVALID,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "액션 수정 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.ACTION_DIFFERENT_OWNER,
                        ErrorCode.LINK_DIFFERENT_OWNER,
                    )
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "액션 수정에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.ACTION_OWNER_NOT_FOUND,
                        ErrorCode.ACTION_NOT_FOUND,
                        ErrorCode.ACTION_LINK_NOT_FOUND,
                    )
                }
            }
        }
    }

internal fun patchActionDocs(): RouteConfig.() -> Unit =
    {
        summary = "액션 부분 수정 API"
        description =
            "보내지 않거나 null로 보낸 필드는 기존 값을 유지해요. 알림이나 반복을 지우려면 전체 수정 API를 사용해요. " +
            "반복이 설정된 액션의 알림 시각은 다음 반복 회차로 계산해요."
        request {
            pathParameter<Long>("id") { description = "액션 ID" }
            body<PatchActionRequest>()
        }
        response {
            code(HttpStatusCode.OK) {
                description = "액션 부분 수정 성공"
                body<ApiResponse<PatchActionResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "액션 부분 수정 요청 유효성 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.ACTION_TITLE_BLANK,
                        ErrorCode.ACTION_TITLE_OVER_MAX,
                        ErrorCode.ACTION_REPEAT_FIELDS_INCOMPLETE,
                        ErrorCode.ACTION_REPEAT_DAYS_EMPTY,
                        ErrorCode.ACTION_REPEAT_TIME_INVALID,
                        ErrorCode.ACTION_REPEAT_TIMEZONE_INVALID,
                        ErrorCode.ACTION_REMINDER_AT_INVALID,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "액션 부분 수정 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.ACTION_DIFFERENT_OWNER)
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "액션 부분 수정에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.ACTION_OWNER_NOT_FOUND, ErrorCode.ACTION_NOT_FOUND)
                }
            }
        }
    }

internal fun deleteActionDocs(): RouteConfig.() -> Unit =
    {
        summary = "액션 삭제 API"
        request {
            pathParameter<Long>("id") { description = "액션 ID" }
        }
        response {
            code(HttpStatusCode.OK) {
                description = "액션 삭제 성공"
                body<EmptySuccessResponse>()
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "액션 삭제 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.ACTION_DIFFERENT_OWNER)
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "액션 삭제 대상 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.ACTION_OWNER_NOT_FOUND)
                }
            }
        }
    }
