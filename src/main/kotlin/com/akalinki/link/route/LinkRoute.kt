package com.akalinki.link.route

import com.akalinki.ai.dto.AiSummaryRequest
import com.akalinki.ai.service.UpdateLinkAiSummaryService
import com.akalinki.auth.domain.JwtPrincipal
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.http.validateBooleanQueryParameter
import com.akalinki.common.response.respondSuccess
import com.akalinki.common.scroll.ScrollRequest
import com.akalinki.link.dto.CopyLinkRequest
import com.akalinki.link.dto.CreateLinkRequest
import com.akalinki.link.dto.PatchLinkRequest
import com.akalinki.link.dto.SetLinkFavoriteRequest
import com.akalinki.link.dto.SetLinkForgottenExclusionRequest
import com.akalinki.link.dto.SetLinkPrivacyRequest
import com.akalinki.link.dto.UpdateLinkRequest
import com.akalinki.link.service.CopyLinkService
import com.akalinki.link.service.CreateLinkService
import com.akalinki.link.service.DeleteLinkService
import com.akalinki.link.service.GetLinkDetailService
import com.akalinki.link.service.GetLinkVersionService
import com.akalinki.link.service.GetLinksService
import com.akalinki.link.service.PatchLinkService
import com.akalinki.link.service.RecordLinkViewService
import com.akalinki.link.service.SetLinkFavoriteService
import com.akalinki.link.service.SetLinkForgottenExclusionService
import com.akalinki.link.service.SetLinkPrivacyService
import com.akalinki.link.service.UpdateLinkService
import com.akalinki.plugin.respondMissingAccessToken
import com.akalinki.todo.dto.PatchLinkTodosRequest
import com.akalinki.todo.service.GetLinkTodosService
import com.akalinki.todo.service.PatchLinkTodosService
import io.github.smiley4.ktoropenapi.resources.delete
import io.github.smiley4.ktoropenapi.resources.get
import io.github.smiley4.ktoropenapi.resources.patch
import io.github.smiley4.ktoropenapi.resources.post
import io.github.smiley4.ktoropenapi.resources.put
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.install
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.routing.Route
import org.koin.ktor.ext.inject

fun Route.linkRoutes() {
    val createLinkService by inject<CreateLinkService>()
    val getLinkDetailService by inject<GetLinkDetailService>()
    val getLinkTodosService by inject<GetLinkTodosService>()
    val getLinkVersionService by inject<GetLinkVersionService>()
    val getLinksService by inject<GetLinksService>()
    val updateLinkService by inject<UpdateLinkService>()
    val setLinkPrivacyService by inject<SetLinkPrivacyService>()
    val patchLinkService by inject<PatchLinkService>()
    val patchLinkTodosService by inject<PatchLinkTodosService>()
    val deleteLinkService by inject<DeleteLinkService>()
    val setLinkFavoriteService by inject<SetLinkFavoriteService>()
    val recordLinkViewService by inject<RecordLinkViewService>()
    val setLinkForgottenExclusionService by inject<SetLinkForgottenExclusionService>()
    val copyLinkService by inject<CopyLinkService>()
    val updateLinkAiSummaryService by inject<UpdateLinkAiSummaryService>()

    authenticate {
        get<LinkResources.Version>(getLinkVersionDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            call.respondSuccess(HttpStatusCode.OK, getLinkVersionService.getLinkVersion(principal.userId))
        }

        post<LinkResources>(createLinkDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<CreateLinkRequest>()
            val response = createLinkService.createLink(principal.userId, request)

            call.respondSuccess(HttpStatusCode.Created, response)
        }
    }

    authenticate(optional = true) {
        get<LinkResources>(getLinksDocs()) { resource ->
            val viewerId =
                call
                    .principal<JwtPrincipal>()
                    ?.userId
            if (viewerId == null && (resource.folderId == null || resource.folderId == 0L)) {
                call.respondMissingAccessToken()
                return@get
            }
            val isPublic =
                call.validateBooleanQueryParameter(
                    value = resource.isPublic,
                    name = "isPublic",
                    errorCode = ErrorCode.COMMON_INVALID_FILTER,
                )
            val isRecent =
                call.validateBooleanQueryParameter(
                    value = resource.isRecent,
                    name = "isRecent",
                    errorCode = ErrorCode.COMMON_INVALID_FILTER,
                )
            val isFrequent =
                call.validateBooleanQueryParameter(
                    value = resource.isFrequent,
                    name = "isFrequent",
                    errorCode = ErrorCode.COMMON_INVALID_FILTER,
                )
            val isForgotten =
                call.validateBooleanQueryParameter(
                    value = resource.isForgotten,
                    name = "isForgotten",
                    errorCode = ErrorCode.COMMON_INVALID_FILTER,
                )
            val isOwner =
                call.validateBooleanQueryParameter(
                    value = resource.isOwner,
                    name = "isOwner",
                    errorCode = ErrorCode.COMMON_INVALID_FILTER,
                )
            val includeTodos =
                call.validateBooleanQueryParameter(
                    value = resource.includeTodos,
                    name = "includeTodos",
                    errorCode = ErrorCode.COMMON_INVALID_FILTER,
                ) ?: true
            val status = resource.status
            val statusValues =
                call.request.queryParameters
                    .getAll("status")
            if (status != null && statusValues?.size != 1) {
                throw BusinessException(ErrorCode.COMMON_INVALID_FILTER)
            }
            val scrollRequest = ScrollRequest(cursor = resource.cursor, size = resource.size)
            val member =
                viewerId?.let {
                    getLinksService.getMemberLinksOrNull(
                        viewerId = it,
                        query = resource.query,
                        folderId = resource.folderId,
                        isFavorite = resource.isFavorite,
                        isPublic = isPublic,
                        isRecent = isRecent,
                        isFrequent = isFrequent,
                        isForgotten = isForgotten,
                        status = status,
                        isOwner = isOwner,
                        orderKey = resource.orderKey,
                        order = resource.order,
                        scrollRequest = scrollRequest,
                        includeTodos = includeTodos,
                    )
                }
            if (member != null) {
                call.respondSuccess(HttpStatusCode.OK, member)
            } else {
                val folderId = resource.folderId ?: throw BusinessException(ErrorCode.AUTH_ACCESS_TOKEN_MISSING)
                val public =
                    getLinksService.getPublicLinks(
                        folderId = folderId,
                        viewerId = viewerId,
                        query = resource.query,
                        isFavorite = resource.isFavorite,
                        isPublic = isPublic,
                        isRecent = isRecent,
                        isFrequent = isFrequent,
                        isForgotten = isForgotten,
                        status = status,
                        isOwner = isOwner,
                        orderKey = resource.orderKey,
                        order = resource.order,
                        scrollRequest = scrollRequest,
                    )
                call.respondSuccess(HttpStatusCode.OK, public)
            }
        }

        get<LinkResources.ById>(getLinkDetailDocs()) { resource ->
            val viewerId =
                call
                    .principal<JwtPrincipal>()
                    ?.userId
            val member =
                viewerId?.let {
                    getLinkDetailService.getMemberLinkDetailOrNull(
                        viewerId = it,
                        linkId = resource.id,
                    )
                }
            if (member != null) {
                call.respondSuccess(HttpStatusCode.OK, member)
            } else {
                call.respondSuccess(HttpStatusCode.OK, getLinkDetailService.getPublicLinkDetail(resource.id))
            }
        }
    }

    authenticate {
        get<LinkResources.ById.Todos>(getLinkTodosDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val response = getLinkTodosService.getLinkTodos(principal.userId, resource.parent.id)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        patch<LinkResources.ById.Todos>(patchLinkTodosDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<PatchLinkTodosRequest>()
            val response = patchLinkTodosService.patchLinkTodos(principal.userId, resource.parent.id, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        put<LinkResources.Ai>(updateLinkAiSummaryDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<AiSummaryRequest>()
            val response = updateLinkAiSummaryService.updateLinkAiSummary(principal.userId, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }
    }

    authenticate {
        put<LinkResources.ById>(updateLinkDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<UpdateLinkRequest>()
            val response = updateLinkService.updateLink(principal.userId, resource.id, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }
    }

    authenticate {
        patch<LinkResources.ById>(patchLinkDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<PatchLinkRequest>()
            val response = patchLinkService.patchLink(principal.userId, resource.id, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }
    }

    authenticate {
        put<LinkResources.ById.Privacy>(setLinkPrivacyDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<SetLinkPrivacyRequest>()
            val response =
                setLinkPrivacyService.setPrivacy(
                    loginId = principal.userId,
                    linkId = resource.parent.id,
                    isPublic = request.isPublic,
                )

            call.respondSuccess(HttpStatusCode.OK, response)
        }
    }

    authenticate {
        put<LinkResources.ById.Favorite>(setLinkFavoriteDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<SetLinkFavoriteRequest>()
            setLinkFavoriteService.setFavorite(principal.userId, resource.parent.id, request.isFavorite)

            call.respondSuccess(HttpStatusCode.OK)
        }
    }

    authenticate {
        post<LinkResources.ById.Views>(recordLinkViewDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            recordLinkViewService.recordView(loginId = principal.userId, linkId = resource.parent.id)

            call.respondSuccess(HttpStatusCode.Created)
        }

        put<LinkResources.ById.ForgottenExclusion>(setLinkForgottenExclusionDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<SetLinkForgottenExclusionRequest>()
            setLinkForgottenExclusionService.setForgottenExclusion(
                loginId = principal.userId,
                linkId = resource.parent.id,
                isExcluded = request.isExcluded,
            )

            call.respondSuccess(HttpStatusCode.OK)
        }
    }

    authenticate {
        post<LinkResources.ById.Copy>(copyLinkDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<CopyLinkRequest>()
            val response = copyLinkService.copyLink(principal.userId, resource.parent.id, request)

            call.respondSuccess(HttpStatusCode.Created, response)
        }
    }

    authenticate {
        delete<LinkResources.ById>(deleteLinkDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            deleteLinkService.deleteLink(principal.userId, resource.id)

            call.respondSuccess(HttpStatusCode.OK)
        }
    }
}
