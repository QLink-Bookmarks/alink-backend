package com.arcalinki.post.route

import com.arcalinki.common.docs.authErrorResponse
import com.arcalinki.common.docs.examples
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.ApiResponse
import com.arcalinki.common.response.ErrorDetail
import com.arcalinki.common.scroll.ScrollResponse
import com.arcalinki.post.dto.CreatePostRequest
import com.arcalinki.post.dto.CreatePostResponse
import com.arcalinki.post.dto.GetPostResponse
import com.arcalinki.post.dto.GetPostsContentResponse
import com.arcalinki.post.dto.UpdatePostRequest
import com.arcalinki.post.dto.UpdatePostResponse
import io.github.smiley4.ktoropenapi.config.RouteConfig
import io.ktor.http.HttpStatusCode

internal fun createPostDocs(): RouteConfig.() -> Unit =
    {
        summary = "게시글 생성 API"
        description = "게시글을 생성합니다. type=ANNOUNCEMENT면 ADMIN/SUPER_ADMIN만 가능하며 전 사용자에게 알림을 발송합니다."
        request {
            body<CreatePostRequest>()
        }
        response {
            code(HttpStatusCode.Created) {
                description = "게시글 생성 성공"
                body<ApiResponse<CreatePostResponse>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "게시글 생성 요청이 올바르지 않음"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.POST_TITLE_BLANK,
                        ErrorCode.POST_TITLE_OVER_MAX,
                        ErrorCode.POST_CONTENTS_BLANK,
                        ErrorCode.POST_TYPE_NOT_SUPPORTED,
                    )
                }
            }
            code(HttpStatusCode.Forbidden) {
                description = "공지사항 관리 권한 없음"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.POST_ANNOUNCEMENT_FORBIDDEN)
                }
            }
            authErrorResponse()
            code(HttpStatusCode.NotFound) {
                description = "작성자 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.POST_AUTHOR_NOT_FOUND)
                }
            }
        }
    }

internal fun updatePostDocs(): RouteConfig.() -> Unit =
    {
        summary = "공지 제목·본문 수정 (알림 재발송 없음)"
        request { body<UpdatePostRequest>() }
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<UpdatePostResponse>>() }
            authErrorResponse()
            code(HttpStatusCode.BadRequest) {
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.COMMON_BAD_REQUEST,
                        ErrorCode.POST_TITLE_BLANK,
                        ErrorCode.POST_TITLE_OVER_MAX,
                        ErrorCode.POST_CONTENTS_BLANK,
                    )
                }
            }
            code(
                HttpStatusCode.Forbidden,
            ) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.POST_ANNOUNCEMENT_FORBIDDEN) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.POST_AUTHOR_NOT_FOUND,
                        ErrorCode.POST_ANNOUNCEMENT_NOT_FOUND,
                    )
                }
            }
            code(HttpStatusCode.UnprocessableEntity) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.POST_FEEDBACK_NOT_EDITABLE) }
            }
        }
    }

internal fun deletePostDocs(): RouteConfig.() -> Unit =
    {
        summary = "공지와 해당 인앱 알림 삭제 (기기 푸시 회수 불가)"
        response {
            code(HttpStatusCode.OK) { body<ApiResponse<Unit>>() }
            authErrorResponse()
            code(
                HttpStatusCode.BadRequest,
            ) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.COMMON_BAD_REQUEST) } }
            code(
                HttpStatusCode.Forbidden,
            ) { body<ApiResponse<ErrorDetail>> { examples(ErrorCode.POST_ANNOUNCEMENT_FORBIDDEN) } }
            code(HttpStatusCode.NotFound) {
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.POST_AUTHOR_NOT_FOUND,
                        ErrorCode.POST_ANNOUNCEMENT_NOT_FOUND,
                    )
                }
            }
            code(HttpStatusCode.UnprocessableEntity) {
                body<ApiResponse<ErrorDetail>> { examples(ErrorCode.POST_FEEDBACK_NOT_EDITABLE) }
            }
        }
    }

internal fun getPostsDocs(): RouteConfig.() -> Unit =
    {
        summary = "게시글 목록 조회 API"
        description = "타입 기본값 ANNOUNCEMENT(대소문자 무관). type=FEEDBACK 은 ADMIN/SUPER_ADMIN 만 조회 가능."
        request {
            queryParameter<String?>("query") { description = "제목 검색어" }
            queryParameter<String?>("type") { description = "게시글 타입(ANNOUNCEMENT, FEEDBACK), 기본값 ANNOUNCEMENT" }
            queryParameter<String?>("orderKey") {
                description = "정렬 기준 (created_at: 만든 순서(id), 기본 desc), 기본값: created_at"
            }
            queryParameter<String?>("order") {
                description = "정렬 방향 (asc / desc). orderKey가 없을 때만 기존 latest(= created_at desc)도 받아요"
            }
            queryParameter<String?>("cursor") { description = "페이지네이션 커서" }
            queryParameter<Int>("size") { description = "페이지 크기, 기본값: 15" }
        }
        response {
            code(HttpStatusCode.OK) {
                description = "게시글 목록 조회 성공"
                body<ApiResponse<ScrollResponse<GetPostsContentResponse>>>()
            }
            code(HttpStatusCode.BadRequest) {
                description = "게시글 목록 조회 요청이 올바르지 않음"
                body<ApiResponse<ErrorDetail>> {
                    examples(
                        ErrorCode.POST_TYPE_NOT_SUPPORTED,
                        ErrorCode.COMMON_INVALID_SORT_ORDER,
                        ErrorCode.COMMON_CURSOR_MALFORMED,
                        ErrorCode.COMMON_CURSOR_ORDER_MISMATCH,
                        ErrorCode.COMMON_CURSOR_FIELD_MISSING,
                    )
                }
            }
            code(HttpStatusCode.Forbidden) {
                description = "피드백 조회 권한 없음"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.POST_FEEDBACK_FORBIDDEN)
                }
            }
        }
    }

internal fun getPostDocs(): RouteConfig.() -> Unit =
    {
        summary = "게시글 상세 조회 API"
        description = "게시글 전체 필드를 반환합니다. FEEDBACK 은 ADMIN/SUPER_ADMIN 만 조회 가능."
        request {
            pathParameter<Long>("id") { description = "게시글 ID" }
        }
        response {
            code(HttpStatusCode.OK) {
                description = "게시글 상세 조회 성공"
                body<ApiResponse<GetPostResponse>>()
            }
            code(HttpStatusCode.Forbidden) {
                description = "피드백 조회 권한 없음"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.POST_FEEDBACK_FORBIDDEN)
                }
            }
            code(HttpStatusCode.NotFound) {
                description = "게시글 조회 실패"
                body<ApiResponse<ErrorDetail>> {
                    examples(ErrorCode.POST_NOT_FOUND)
                }
            }
        }
    }
