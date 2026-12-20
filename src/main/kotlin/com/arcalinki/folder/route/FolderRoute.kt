package com.arcalinki.folder.route

import com.arcalinki.auth.domain.JwtPrincipal
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.http.validateBooleanQueryParameter
import com.arcalinki.common.response.respondSuccess
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.folder.dto.AcceptFolderInvitationRequest
import com.arcalinki.folder.dto.CreateFolderInvitationRequest
import com.arcalinki.folder.dto.CreateFolderRequest
import com.arcalinki.folder.dto.SetFolderPrivacyRequest
import com.arcalinki.folder.dto.TransferFolderOwnerRequest
import com.arcalinki.folder.dto.UpdateFolderRequest
import com.arcalinki.folder.service.AcceptFolderInvitationService
import com.arcalinki.folder.service.CreateFolderInvitationService
import com.arcalinki.folder.service.CreateFolderService
import com.arcalinki.folder.service.DeleteFolderMemberService
import com.arcalinki.folder.service.DeleteFolderService
import com.arcalinki.folder.service.GetFolderMembersService
import com.arcalinki.folder.service.GetFolderService
import com.arcalinki.folder.service.GetFoldersService
import com.arcalinki.folder.service.SetFolderPrivacyService
import com.arcalinki.folder.service.TransferFolderOwnerService
import com.arcalinki.folder.service.UpdateFolderService
import io.github.smiley4.ktoropenapi.resources.delete
import io.github.smiley4.ktoropenapi.resources.get
import io.github.smiley4.ktoropenapi.resources.post
import io.github.smiley4.ktoropenapi.resources.put
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.routing.Route
import org.koin.ktor.ext.inject

fun Route.folderRoutes() {
    val createFolderService by inject<CreateFolderService>()
    val deleteFolderMemberService by inject<DeleteFolderMemberService>()
    val createFolderInvitationService by inject<CreateFolderInvitationService>()
    val acceptFolderInvitationService by inject<AcceptFolderInvitationService>()
    val deleteFolderService by inject<DeleteFolderService>()
    val getFolderMembersService by inject<GetFolderMembersService>()
    val getFolderService by inject<GetFolderService>()
    val getFoldersService by inject<GetFoldersService>()
    val updateFolderService by inject<UpdateFolderService>()
    val setFolderPrivacyService by inject<SetFolderPrivacyService>()
    val transferFolderOwnerService by inject<TransferFolderOwnerService>()

    authenticate(optional = true) {
        get<FolderResources.ById>(getFolderDocs()) { resource ->
            val viewerId =
                call
                    .principal<JwtPrincipal>()
                    ?.userId
            val member = viewerId?.let { getFolderService.getMemberFolderOrNull(folderId = resource.id, viewerId = it) }
            if (member != null) {
                call.respondSuccess(HttpStatusCode.OK, member)
            } else {
                call.respondSuccess(HttpStatusCode.OK, getFolderService.getPublicFolder(resource.id))
            }
        }
    }

    authenticate {
        get<FolderResources>(getFoldersDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val isOwner =
                call.validateBooleanQueryParameter(
                    value = resource.isOwner,
                    name = "isOwner",
                    errorCode = ErrorCode.COMMON_INVALID_FILTER,
                )
            val response =
                getFoldersService.getFolders(
                    loginId = principal.userId,
                    query = resource.query,
                    orderKey = resource.orderKey,
                    order = resource.order,
                    scrollRequest =
                        ScrollRequest(
                            cursor = resource.cursor,
                            size = resource.size,
                        ),
                    isOwner = isOwner,
                )

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        post<FolderResources>(createFolderDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<CreateFolderRequest>()
            val response = createFolderService.createFolder(principal.userId, request)

            call.respondSuccess(HttpStatusCode.Created, response)
        }

        post<FolderResources.ById>(createFolderInvitationDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<CreateFolderInvitationRequest>()
            val response = createFolderInvitationService.createInvitation(principal.userId, resource.id, request)

            call.response
                .header(HttpHeaders.CacheControl, "no-store")
            call.respondSuccess(HttpStatusCode.Created, response)
        }

        put<FolderResources.ById.Members>(acceptFolderInvitationDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<AcceptFolderInvitationRequest>()
            val response = acceptFolderInvitationService.acceptInvitation(principal.userId, resource.parent.id, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        get<FolderResources.ById.Members>(getFolderMembersDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val response =
                getFolderMembersService.getFolderMembers(
                    loginId = principal.userId,
                    folderId = resource.parent.id,
                )

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        delete<FolderResources.ById.Members.MemberById>(deleteFolderMemberDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            deleteFolderMemberService.deleteMember(
                loginId = principal.userId,
                folderId = resource.parent.parent.id,
                memberId = resource.memberId,
            )

            call.respondSuccess(HttpStatusCode.OK)
        }

        put<FolderResources.ById>(updateFolderDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<UpdateFolderRequest>()
            val response = updateFolderService.updateFolder(principal.userId, resource.id, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        put<FolderResources.ById.Privacy>(setFolderPrivacyDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<SetFolderPrivacyRequest>()
            val response =
                setFolderPrivacyService.setPrivacy(
                    loginId = principal.userId,
                    folderId = resource.parent.id,
                    isPublic = request.isPublic,
                )

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        put<FolderResources.ById.Owner>(transferFolderOwnerDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<TransferFolderOwnerRequest>()
            transferFolderOwnerService.transferOwner(
                loginId = principal.userId,
                folderId = resource.parent.id,
                ownerId = request.ownerId,
            )

            call.respondSuccess(HttpStatusCode.OK)
        }

        delete<FolderResources.ById>(deleteFolderDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            deleteFolderService.deleteFolder(
                loginId = principal.userId,
                folderId = resource.id,
                onDelete = resource.onDelete,
                targetFolderId = resource.targetFolderId,
            )

            call.respondSuccess(HttpStatusCode.OK)
        }
    }
}
