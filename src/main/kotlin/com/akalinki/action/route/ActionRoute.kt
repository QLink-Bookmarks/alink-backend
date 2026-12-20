package com.akalinki.action.route

import com.akalinki.action.dto.CompleteActionRequest
import com.akalinki.action.dto.CreateActionRequest
import com.akalinki.action.dto.PatchActionRequest
import com.akalinki.action.dto.UpdateActionRequest
import com.akalinki.action.service.CompleteActionService
import com.akalinki.action.service.CreateActionService
import com.akalinki.action.service.DeleteActionService
import com.akalinki.action.service.GetActionCountsService
import com.akalinki.action.service.GetActionsService
import com.akalinki.action.service.PatchActionService
import com.akalinki.action.service.UpdateActionService
import com.akalinki.auth.domain.JwtPrincipal
import com.akalinki.common.docs.deprecated
import com.akalinki.common.response.respondSuccess
import com.akalinki.common.scroll.ScrollRequest
import io.github.smiley4.ktoropenapi.resources.delete
import io.github.smiley4.ktoropenapi.resources.get
import io.github.smiley4.ktoropenapi.resources.patch
import io.github.smiley4.ktoropenapi.resources.post
import io.github.smiley4.ktoropenapi.resources.put
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import org.koin.ktor.ext.inject

fun Route.actionRoutes() {
    val createActionService by inject<CreateActionService>()
    val updateActionService by inject<UpdateActionService>()
    val patchActionService by inject<PatchActionService>()
    val completeActionService by inject<CompleteActionService>()
    val deleteActionService by inject<DeleteActionService>()
    val getActionsService by inject<GetActionsService>()
    val getActionCountsService by inject<GetActionCountsService>()

    suspend fun RoutingContext.getActions(resource: ActionQuery) {
        val principal = call.principal<JwtPrincipal>()!!
        val response =
            getActionsService.getActions(
                loginId = principal.userId,
                query = resource.query,
                status = resource.status,
                orderKey = resource.orderKey,
                order = resource.order,
                scrollRequest =
                    ScrollRequest(
                        cursor = resource.cursor,
                        size = resource.size,
                    ),
                isCompleted = resource.isCompleted,
                reminderAt = resource.reminderAt,
            )

        call.respondSuccess(HttpStatusCode.OK, response)
    }

    suspend fun RoutingContext.getActionCounts() {
        val principal = call.principal<JwtPrincipal>()!!
        val response = getActionCountsService.getActionCounts(principal.userId)

        call.respondSuccess(HttpStatusCode.OK, response)
    }

    suspend fun RoutingContext.createAction() {
        val principal = call.principal<JwtPrincipal>()!!
        val request = call.receive<CreateActionRequest>()
        val response = createActionService.createAction(principal.userId, request)

        call.respondSuccess(HttpStatusCode.Created, response)
    }

    suspend fun RoutingContext.updateAction(id: Long) {
        val principal = call.principal<JwtPrincipal>()!!
        val request = call.receive<UpdateActionRequest>()
        val response = updateActionService.updateAction(principal.userId, id, request)

        call.respondSuccess(HttpStatusCode.OK, response)
    }

    suspend fun RoutingContext.patchAction(id: Long) {
        val principal = call.principal<JwtPrincipal>()!!
        val request = call.receive<PatchActionRequest>()
        val response = patchActionService.patchAction(principal.userId, id, request)

        call.respondSuccess(HttpStatusCode.OK, response)
    }

    suspend fun RoutingContext.completeAction(id: Long) {
        val principal = call.principal<JwtPrincipal>()!!
        val request = call.receive<CompleteActionRequest>()
        val response = completeActionService.completeAction(principal.userId, id, request)

        call.respondSuccess(HttpStatusCode.OK, response)
    }

    suspend fun RoutingContext.deleteAction(id: Long) {
        val principal = call.principal<JwtPrincipal>()!!
        deleteActionService.deleteAction(principal.userId, id)

        call.respondSuccess(HttpStatusCode.OK)
    }

    authenticate {
        get<LegacyActionResources>(getActionsDocs().deprecated()) { resource -> getActions(resource.toQuery()) }
        get<ActionResources>(getActionsDocs()) { resource -> getActions(resource.toQuery()) }

        get<LegacyActionResources.Counts>(getActionCountsDocs().deprecated()) { getActionCounts() }
        get<ActionResources.Counts>(getActionCountsDocs()) { getActionCounts() }

        post<LegacyActionResources>(createActionDocs().deprecated()) { createAction() }
        post<ActionResources>(createActionDocs()) { createAction() }

        put<LegacyActionResources.ById>(updateActionDocs().deprecated()) { resource -> updateAction(resource.id) }
        put<ActionResources.ById>(updateActionDocs()) { resource -> updateAction(resource.id) }

        patch<LegacyActionResources.ById>(patchActionDocs().deprecated()) { resource -> patchAction(resource.id) }
        patch<ActionResources.ById>(patchActionDocs()) { resource -> patchAction(resource.id) }

        put<LegacyActionResources.ById.Completed>(completeActionDocs().deprecated()) { resource ->
            completeAction(resource.parent.id)
        }
        put<ActionResources.ById.Completed>(completeActionDocs()) { resource -> completeAction(resource.parent.id) }

        delete<LegacyActionResources.ById>(deleteActionDocs().deprecated()) { resource -> deleteAction(resource.id) }
        delete<ActionResources.ById>(deleteActionDocs()) { resource -> deleteAction(resource.id) }
    }
}

private data class ActionQuery(
    val query: String?,
    val status: String?,
    val orderKey: String?,
    val order: String?,
    val cursor: String?,
    val size: Int,
    val isCompleted: Boolean?,
    val reminderAt: String?,
)

private fun LegacyActionResources.toQuery() =
    ActionQuery(
        query = query,
        status = status,
        orderKey = orderKey,
        order = order,
        cursor = cursor,
        size = size,
        isCompleted = isCompleted,
        reminderAt = reminderAt,
    )

private fun ActionResources.toQuery() =
    ActionQuery(
        query = query,
        status = status,
        orderKey = orderKey,
        order = order,
        cursor = cursor,
        size = size,
        isCompleted = isCompleted,
        reminderAt = reminderAt,
    )
