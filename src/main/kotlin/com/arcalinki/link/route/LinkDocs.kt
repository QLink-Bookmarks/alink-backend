package com.arcalinki.link.route

import com.arcalinki.action.dto.LinkActionsResponse
import com.arcalinki.action.dto.PatchLinkActionsRequest
import com.arcalinki.ai.dto.AiSummaryRequest
import com.arcalinki.ai.dto.AiSummaryResponse
import com.arcalinki.common.docs.authErrorResponse
import com.arcalinki.common.docs.examples
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.ApiResponse
import com.arcalinki.common.response.EmptySuccessResponse
import com.arcalinki.common.response.ErrorDetail
import com.arcalinki.common.scroll.ScrollResponse
import com.arcalinki.link.dto.CopyLinkRequest
import com.arcalinki.link.dto.CopyLinkResponse
import com.arcalinki.link.dto.CreateLinkRequest
import com.arcalinki.link.dto.CreateLinkResponse
import com.arcalinki.link.dto.GetLinkDetailResponse
import com.arcalinki.link.dto.GetLinkVersionResponse
import com.arcalinki.link.dto.GetLinksContentResponse
import com.arcalinki.link.dto.LinkPrivacyResponse
import com.arcalinki.link.dto.PatchLinkRequest
import com.arcalinki.link.dto.PatchLinkResponse
import com.arcalinki.link.dto.SetLinkFavoriteRequest
import com.arcalinki.link.dto.SetLinkForgottenExclusionRequest
import com.arcalinki.link.dto.SetLinkPrivacyRequest
import com.arcalinki.link.dto.UpdateLinkRequest
import com.arcalinki.link.dto.UpdateLinkResponse
import io.github.smiley4.ktoropenapi.config.ResponsesConfig
import io.github.smiley4.ktoropenapi.config.RouteConfig
import io.ktor.http.HttpStatusCode

private const val AI_FAILURE_DESCRIPTION =
    "소유자와 멤버에게는 status가 F일 때 aiFailure가 실패 대분류(reason)와 제공자 ID(providerId)를 제공해요. " +
        "사유가 기록되지 않았으면 reason은 LEGACY이고, 작업이 없으면 providerId는 null이에요. " +
        "다른 상태에서는 aiFailure가 null이에요. "

internal fun createLinkDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 생성 API"
        request { body<CreateLinkRequest>() }
        response {
            code(HttpStatusCode.Created) {
                description = "링크 생성 성공"
                body<ApiResponse<CreateLinkResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "링크 생성 요청 유효성 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.LINK_URL_BLANK,
                        ErrorCode.LINK_URL_WRONG_FORMAT,
                        ErrorCode.LINK_URL_NOT_HTTP,
                        ErrorCode.LINK_URL_WRONG_HOST,
                        ErrorCode.LINK_TITLE_BLANK,
                        ErrorCode.LINK_TITLE_OVER_MAX,
                        ErrorCode.LINK_THUMBNAIL_URL_NOT_ALLOWED,
                        ErrorCode.LINK_FAVICON_URL_NOT_ALLOWED,
                        ErrorCode.LINK_SOURCE_TYPE_NOT_ALLOWED,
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
            linkPublicationErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "링크 생성 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_FOLDER_ACCESS_DENIED)
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "링크 생성에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_OWNER_NOT_FOUND,
                        ErrorCode.LINK_FOLDER_NOT_FOUND,
                    )
                }
            }
        }
    }

internal fun updateLinkAiSummaryDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 AI 요약 요청 API"
        request { body<AiSummaryRequest>() }
        response {
            code(HttpStatusCode.OK) {
                description = "링크 AI 요약 요청 접수 성공"
                body<ApiResponse<AiSummaryResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "링크 AI 요약 요청이 올바르지 않음"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.LINK_URL_BLANK,
                        ErrorCode.LINK_URL_WRONG_FORMAT,
                        ErrorCode.LINK_URL_NOT_HTTP,
                        ErrorCode.LINK_URL_WRONG_HOST,
                        ErrorCode.LINK_TITLE_BLANK,
                        ErrorCode.LINK_TITLE_OVER_MAX,
                        ErrorCode.LINK_THUMBNAIL_URL_NOT_ALLOWED,
                        ErrorCode.LINK_FAVICON_URL_NOT_ALLOWED,
                        ErrorCode.LINK_AI_EXISTING_LINK_CONTENT_NOT_ALLOWED,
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
                description = "링크 AI 요약 요청 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_DIFFERENT_OWNER,
                        ErrorCode.AI_USER_PROVIDER_ACCESS_DENIED,
                        ErrorCode.LINK_FOLDER_ACCESS_DENIED,
                    )
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "링크 AI 요약 요청 대상 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_NOT_FOUND,
                        ErrorCode.AI_USER_PROVIDER_NOT_FOUND,
                        ErrorCode.AI_PROVIDER_NOT_FOUND,
                        ErrorCode.AI_MODEL_NOT_FOUND,
                        ErrorCode.LINK_OWNER_NOT_FOUND,
                        ErrorCode.LINK_FOLDER_NOT_FOUND,
                    )
                }
            }
            code(HttpStatusCode.UnprocessableEntity) {
                description = "요약에 사용할 제공자 또는 모델이 비활성이거나 제공자의 프롬프트 설정이 없음"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.AI_PROVIDER_INACTIVE,
                        ErrorCode.AI_MODEL_INACTIVE,
                        ErrorCode.AI_PROMPT_SPEC_NOT_CONFIGURED,
                    )
                }
            }
        }
    }

internal fun getLinkDetailDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 상세 조회 API"
        description =
            "로그인은 선택이에요. 소유자와 멤버의 응답은 access가 MEMBER예요. " +
            "본문 기록이 없으면 content가 null이고, 수집 중이면 content.isPending이 true예요. " +
            "로그인한 사용자가 링크를 소유하면 isOwner가 true예요. " +
            AI_FAILURE_DESCRIPTION +
            "외부 열람 응답은 access가 PUBLIC이고 원문과 폴더 정보, thumbnailUrl, faviconUrl, isVideo, content.excerpt를 제공해요. " +
            "actions는 null이고, isOwner, memo, createdAt 등은 포함하지 않아요. " +
            "수집된 발췌나 이미지가 없으면 해당 값은 null이에요."
        protected = false
        request {
            pathParameter<Long>("id") { description = "링크 ID" }
        }
        response {
            code(HttpStatusCode.OK) {
                description = "링크 상세 조회 성공"
                body<ApiResponse<GetLinkDetailResponse>>()
            }
            authErrorResponse()
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_BAD_REQUEST) }
            }
            code(HttpStatusCode.NotFound) {
                description = "링크 상세 조회 대상 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_NOT_FOUND)
                }
            }
        }
    }

internal fun getLinkActionsDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크별 액션 조회 API"
        description = "링크 주인과 공유 폴더 멤버가 링크의 액션을 ID 오름차순으로 조회해요."
        request {
            pathParameter<Long>("id") { description = "링크 ID" }
        }
        response {
            code(HttpStatusCode.OK) {
                description = "링크별 액션 조회 성공"
                body<ApiResponse<LinkActionsResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_BAD_REQUEST) }
            }
            authErrorResponse()
            code(HttpStatusCode.NotFound) {
                description = "링크별 액션 조회에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.ACTION_OWNER_NOT_FOUND, ErrorCode.ACTION_LINK_NOT_FOUND)
                }
            }
        }
    }

internal fun patchLinkActionsDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크별 액션 일괄 저장 API"
        description =
            "링크 주인이 액션의 추가·수정·삭제를 한 번에 저장해요. 요청에 없는 액션은 유지해요. " +
            "수정 항목에서 생략한 알림·반복 필드는 지워요. 한 항목이라도 거절되면 전체 저장을 취소해요. " +
            "삭제, 수정, 생성 순서로 각 목록의 앞부터 확인하며 처음 거절된 항목의 위치를 error.target에 표시해요. " +
            "error.target은 요청 이름과 관계없이 todoIdsToDelete[i], todosToUpdate[i], todosToCreate[i]로 표시해요."
        request {
            pathParameter<Long>("id") { description = "링크 ID" }
            body<PatchLinkActionsRequest>()
        }
        response {
            code(HttpStatusCode.OK) {
                description = "저장된 링크의 액션 전체 목록 (ID 오름차순)"
                body<ApiResponse<LinkActionsResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "액션 일괄 저장 요청 유효성 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.COMMON_BAD_REQUEST, ErrorCode.ACTION_DUPLICATE_ID)
                    examples(
                        ErrorCode.ACTION_TITLE_BLANK,
                        ErrorCode.ACTION_TITLE_OVER_MAX,
                        ErrorCode.ACTION_REPEAT_FIELDS_INCOMPLETE,
                        ErrorCode.ACTION_REPEAT_DAYS_EMPTY,
                        ErrorCode.ACTION_REPEAT_TIME_INVALID,
                        ErrorCode.ACTION_REPEAT_TIMEZONE_INVALID,
                        target = "todosToUpdate[0]",
                    )
                    examples(ErrorCode.ACTION_REMINDER_AT_INVALID, target = "todosToCreate[0]")
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "액션 일괄 저장 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_DIFFERENT_OWNER)
                    examples(ErrorCode.ACTION_DIFFERENT_OWNER, target = "todosToUpdate[0]")
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "액션 일괄 저장에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.ACTION_OWNER_NOT_FOUND, ErrorCode.ACTION_LINK_NOT_FOUND)
                    examples(ErrorCode.ACTION_NOT_FOUND, target = "todoIdsToDelete[0]")
                }
            }
        }
    }

internal fun getLinksDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 검색 API"
        description =
            "query가 있으면 본문까지 찾아요. 저장일·제목·유사도 정렬에서는 메타데이터가 일치한 링크를 먼저 둬요. " +
            "%·_·역슬래시는 글자 그대로 찾고, 1자 검색어는 본문을 찾지 않아요. " +
            "폴더 범위에서는 현재 폴더 소유자와 멤버만 기존 목록 응답을 받아요. " +
            "공개 폴더 열람에는 로그인이 선택이에요. 외부 열람은 folderId와 created_at·title 정렬(asc / desc), " +
            "isPublic·status·isOwner 필터를 지원해요. " +
            "전체 개인 목록은 인증이 필요해요. 개인·멤버 목록은 요청한 사용자의 최근 14일 열람 수(recentViewCount, 없으면 0)와 " +
            "마지막 열람 시각(lastViewedAt, 없으면 null)을 제공해요. " +
            AI_FAILURE_DESCRIPTION +
            "외부 열람 목록 항목은 id, title, url, thumbnailUrl, faviconUrl, isVideo, contentExcerpt를 제공해요. " +
            "수집된 발췌나 이미지가 없으면 해당 값은 null이에요."
        protected = false
        request {
            queryParameter<String?>("query") { description = "검색어 (1자면 본문 미검색, %·_·역슬래시는 글자 그대로)" }
            queryParameter<Long?>("folderId") { description = "폴더 ID 필터" }
            queryParameter<Boolean?>("isFavorite") { description = "바로가기 필터 (true: 바로가기만, false: 일반만, 미지정: 전체)" }
            queryParameter<Boolean?>("isRecent") {
                description =
                    "최근 링크 필터. 소문자 true 또는 false를 한 번만 보내요. " +
                    "true는 개인 목록과 공유 폴더 멤버 목록에서 조회 시각 기준 96시간 전 이후에 저장한 링크만 반환해요. " +
                    "false 또는 미지정이면 저장일 필터를 적용하지 않아요. " +
                    "잘못된 값이나 중복 값은 400 COMMON_INVALID_FILTER (COM_400_0003)을 반환해요."
            }
            queryParameter<String?>("status") {
                description =
                    "링크 상태 필터. G·A·C·F 중 하나를 대소문자 구분 없이 한 번만 보내요. " +
                    "잘못된 값이나 중복 값은 400 COMMON_INVALID_FILTER를 반환해요."
            }
            queryParameter<Boolean?>("isOwner") {
                description =
                    "소유자 필터. 소문자 true면 내 링크만, false면 읽을 수 있는 다른 사용자의 링크만 조회해요. " +
                    "로그인하지 않은 외부 열람에서는 true면 빈 목록을, false면 읽을 수 있는 공개 링크를 반환해요. " +
                    "한 번만 보낼 수 있으며 잘못된 값이나 중복 값은 400 COMMON_INVALID_FILTER를 반환해요."
            }
            queryParameter<Boolean?>("isFrequent") {
                description = "최근 14일 동안 3번 이상 연 링크를 골라요. false면 그 밖의 링크를 조회해요. " +
                    "소문자 true 또는 false를 한 번만 보내요. 공개 폴더 외부 열람에서는 지정할 수 없어요."
            }
            queryParameter<Boolean?>("isForgotten") {
                description = "저장한 지 90일 이상이고 60일 이상 열지 않은 내 링크 중 제외하지 않은 링크를 골라요. " +
                    "false면 그 밖의 링크를 조회해요. 소문자 true 또는 false를 한 번만 보내요. " +
                    "공개 폴더 외부 열람에서는 지정할 수 없어요."
            }
            queryParameter<String?>("orderKey") {
                description =
                    "정렬 기준 (created_at: 기본 desc / title: 기본 asc / similarity: desc만), 기본값: created_at. " +
                    "개인·멤버 목록에서는 recent_view_count(desc만)와 last_viewed_at(기본 asc)도 지원해요. " +
                    "last_viewed_at은 열람 기록이 없으면 저장 시각을 써요. 같은 값이면 id를 같은 방향으로 이어 정렬해요."
            }
            queryParameter<String?>("order") {
                description =
                    "정렬 방향 (asc / desc). orderKey가 없을 때만 기존 latest(= created_at desc) / earliest(= created_at asc) / " +
                    "laxico(= title asc) / similar(= similarity desc)도 받아요. 외부 열람의 제목 정렬은 orderKey=title로 지정해요"
            }
            queryParameter<Boolean?>("isPublic") {
                description =
                    "공개 필터. 소문자 true 또는 false를 한 번만 보내요. " +
                    "공개 폴더의 외부 열람자가 false를 지정하면 빈 목록을 반환해요. " +
                    "잘못된 값이나 중복 값은 400 COMMON_INVALID_FILTER (COM_400_0003)을 반환해요."
            }
            queryParameter<Boolean?>("includeActions") {
                description =
                    "액션 집계 포함 여부. 소문자 true 또는 false를 한 번만 보내요. 기본값은 true예요. " +
                    "false면 개인·멤버 목록의 actionCounts에 있는 모든 개수가 0이에요. " +
                    "공개 폴더 외부 열람 응답에는 액션 집계가 없어요. " +
                    "잘못된 값이나 중복 값은 400 COMMON_INVALID_FILTER (COM_400_0003)을 반환해요."
            }
            queryParameter<Boolean?>("includeTodos") {
                description = "includeActions의 옛 이름이에요. includeActions와 함께 보내면 includeActions를 써요."
                deprecated = true
            }
            queryParameter<String?>("cursor") {
                description =
                    "같은 정렬에서 다음 페이지를 읽는 커서. 요청한 권한과 필터가 적용된 결과에서 경계 이후를 읽어요."
            }
            queryParameter<Int>("size") { description = "페이지 크기, 기본값: 15" }
        }
        response {
            code(HttpStatusCode.OK) {
                description = "링크 검색 성공"
                body<ApiResponse<ScrollResponse<GetLinksContentResponse>>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "링크 검색 요청이 올바르지 않음"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.COMMON_INVALID_FILTER,
                        ErrorCode.COMMON_INVALID_SORT_ORDER,
                        ErrorCode.COMMON_CURSOR_MALFORMED,
                        ErrorCode.COMMON_CURSOR_ORDER_MISMATCH,
                        ErrorCode.COMMON_CURSOR_FIELD_MISSING,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.NotFound) {
                description = "링크 검색에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_OWNER_NOT_FOUND, ErrorCode.FOLDER_NOT_FOUND)
                }
            }
        }
    }

internal fun getLinkVersionDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 변경 확인 API"
        description = "읽을 수 있는 링크와 관련 폴더·멤버십·액션의 상태를 64자리 해시로 반환해요. 이전 값과 같은지만 비교해요."
        response {
            code(HttpStatusCode.OK) {
                description = "링크 버전 조회 성공"
                body<ApiResponse<GetLinkVersionResponse>>()
            }
            authErrorResponse()
            code(HttpStatusCode.NotFound) {
                description = "사용자 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_OWNER_NOT_FOUND)
                }
            }
        }
    }

internal fun updateLinkDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 수정 API"
        request {
            pathParameter<Long>("id") { description = "링크 ID" }
            body<UpdateLinkRequest>()
        }
        response {
            code(HttpStatusCode.OK) {
                description = "링크 수정 성공"
                body<ApiResponse<UpdateLinkResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "링크 수정 요청 유효성 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.LINK_URL_BLANK,
                        ErrorCode.LINK_URL_WRONG_FORMAT,
                        ErrorCode.LINK_URL_NOT_HTTP,
                        ErrorCode.LINK_URL_WRONG_HOST,
                        ErrorCode.LINK_TITLE_BLANK,
                        ErrorCode.LINK_TITLE_OVER_MAX,
                        ErrorCode.LINK_THUMBNAIL_URL_NOT_ALLOWED,
                        ErrorCode.LINK_FAVICON_URL_NOT_ALLOWED,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "링크 수정 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_DIFFERENT_OWNER,
                        ErrorCode.LINK_FOLDER_ACCESS_DENIED,
                    )
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "링크 수정에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_OWNER_NOT_FOUND,
                        ErrorCode.LINK_NOT_FOUND,
                        ErrorCode.LINK_FOLDER_NOT_FOUND,
                    )
                }
            }
        }
    }

internal fun patchLinkDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 부분 수정 API"
        request {
            pathParameter<Long>("id") { description = "링크 ID" }
            body<PatchLinkRequest>()
        }
        response {
            code(HttpStatusCode.OK) {
                description = "링크 부분 수정 성공"
                body<ApiResponse<PatchLinkResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "링크 부분 수정 요청 유효성 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.LINK_TITLE_BLANK,
                        ErrorCode.LINK_TITLE_OVER_MAX,
                        ErrorCode.ACTION_TITLE_BLANK,
                        ErrorCode.ACTION_TITLE_OVER_MAX,
                        ErrorCode.ACTION_DIFFERENT_LINK,
                        ErrorCode.ACTION_DUPLICATE_ID,
                        ErrorCode.ACTION_REPEAT_FIELDS_INCOMPLETE,
                        ErrorCode.ACTION_REPEAT_DAYS_EMPTY,
                        ErrorCode.ACTION_REPEAT_TIME_INVALID,
                        ErrorCode.ACTION_REPEAT_TIMEZONE_INVALID,
                    )
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "링크 부분 수정 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_DIFFERENT_OWNER,
                        ErrorCode.LINK_FOLDER_ACCESS_DENIED,
                        ErrorCode.ACTION_DIFFERENT_OWNER,
                    )
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "링크 부분 수정에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_OWNER_NOT_FOUND,
                        ErrorCode.LINK_NOT_FOUND,
                        ErrorCode.LINK_FOLDER_NOT_FOUND,
                        ErrorCode.ACTION_NOT_FOUND,
                    )
                }
            }
        }
    }

private fun ResponsesConfig.linkPublicationErrorResponse() {
    code(HttpStatusCode.UnprocessableEntity) {
        description = "전체 공개 폴더의 링크만 공개 가능"
        body<ApiResponse<ErrorDetail>> {
            examples(ErrorCode.LINK_PUBLIC_FOLDER_REQUIRED)
        }
    }
}

internal fun setLinkPrivacyDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 공개 설정 API"
        request {
            pathParameter<Long>("id") { description = "링크 ID" }
            body<SetLinkPrivacyRequest>()
        }
        response {
            code(HttpStatusCode.OK) {
                body<ApiResponse<LinkPrivacyResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_BAD_REQUEST) }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.LINK_DIFFERENT_OWNER) }
            }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.LINK_OWNER_NOT_FOUND, ErrorCode.LINK_NOT_FOUND) }
            }
            linkPublicationErrorResponse()
        }
    }

internal fun setLinkFavoriteDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 바로가기 설정 API"
        request {
            pathParameter<Long>("id") { description = "링크 ID" }
            body<SetLinkFavoriteRequest>()
        }
        response {
            code(HttpStatusCode.OK) {
                description = "링크 바로가기 설정 성공"
                body<EmptySuccessResponse>()
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "링크 바로가기 설정 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_DIFFERENT_OWNER)
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "링크 바로가기 설정 대상 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_OWNER_NOT_FOUND,
                        ErrorCode.LINK_NOT_FOUND,
                    )
                }
            }
        }
    }

internal fun recordLinkViewDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 원본 열람 기록 API"
        request {
            pathParameter<Long>("id") { description = "열람한 링크 ID" }
        }
        response {
            code(HttpStatusCode.Created) {
                description = "링크 열람 기록 성공"
                body<EmptySuccessResponse>()
            }
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_BAD_REQUEST) }
            }
            authErrorResponse()
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.LINK_OWNER_NOT_FOUND, ErrorCode.LINK_NOT_FOUND) }
            }
        }
    }

internal fun setLinkForgottenExclusionDocs(): RouteConfig.() -> Unit =
    {
        summary = "잊고 있던 링크 제외 설정 API"
        request {
            pathParameter<Long>("id") { description = "링크 ID" }
            body<SetLinkForgottenExclusionRequest>()
        }
        response {
            code(HttpStatusCode.OK) {
                description = "잊고 있던 링크 제외 설정 성공"
                body<EmptySuccessResponse>()
            }
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_BAD_REQUEST) }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.LINK_DIFFERENT_OWNER) }
            }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.LINK_OWNER_NOT_FOUND, ErrorCode.LINK_NOT_FOUND) }
            }
        }
    }

internal fun copyLinkDocs(): RouteConfig.() -> Unit =
    {
        summary = "공유 폴더 링크 복사 API"
        request {
            pathParameter<Long>("id") { description = "복사할 링크 ID" }
            body<CopyLinkRequest>()
        }
        response {
            code(HttpStatusCode.Created) {
                description = "공유 폴더 링크 복사 성공"
                body<ApiResponse<CopyLinkResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "공유 폴더 링크 복사 요청 유효성 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_COPY_FOLDER_MISMATCH)
                }
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "공유 폴더 링크 복사 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_SHARED_FOLDER_ACCESS_DENIED,
                        ErrorCode.FOLDER_DIFFERENT_OWNER,
                    )
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "공유 폴더 링크 복사에 필요한 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.LINK_OWNER_NOT_FOUND,
                        ErrorCode.LINK_SHARE_FOLDER_NOT_FOUND,
                        ErrorCode.LINK_TARGET_FOLDER_NOT_FOUND,
                        ErrorCode.LINK_NOT_FOUND,
                        ErrorCode.LINK_COPY_LINK_FOLDER_NOT_FOUND,
                    )
                }
            }
            code(HttpStatusCode.UnprocessableEntity) {
                description = "공유 폴더 링크 복사 대상이 공유 폴더가 아님"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_COPY_NOT_SHARED_FOLDER)
                }
            }
        }
    }

internal fun deleteLinkDocs(): RouteConfig.() -> Unit =
    {
        summary = "링크 삭제 API"
        request {
            pathParameter<Long>("id") { description = "링크 ID" }
        }
        response {
            code(HttpStatusCode.OK) {
                description = "링크 삭제 성공"
                body<EmptySuccessResponse>()
            }
            authErrorResponse()
            code(HttpStatusCode.Forbidden) {
                description = "링크 삭제 권한 검증 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_DIFFERENT_OWNER)
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "링크 삭제 대상 리소스 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.LINK_OWNER_NOT_FOUND)
                }
            }
        }
    }
