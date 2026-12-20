package com.akalinki.todo.route

import com.akalinki.auth.domain.JwtPrincipal
import com.akalinki.common.response.respondSuccess
import com.akalinki.common.scroll.ScrollRequest
import com.akalinki.todo.dto.CompleteTodoRequest
import com.akalinki.todo.dto.CreateTodoRequest
import com.akalinki.todo.dto.PatchTodoRequest
import com.akalinki.todo.dto.UpdateTodoRequest
import com.akalinki.todo.service.CompleteTodoService
import com.akalinki.todo.service.CreateTodoService
import com.akalinki.todo.service.DeleteTodoService
import com.akalinki.todo.service.GetTodoCountsService
import com.akalinki.todo.service.GetTodosService
import com.akalinki.todo.service.PatchTodoService
import com.akalinki.todo.service.UpdateTodoService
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
import org.koin.ktor.ext.inject

fun Route.todoRoutes() {
    val createTodoService by inject<CreateTodoService>()
    val updateTodoService by inject<UpdateTodoService>()
    val patchTodoService by inject<PatchTodoService>()
    val completeTodoService by inject<CompleteTodoService>()
    val deleteTodoService by inject<DeleteTodoService>()
    val getTodosService by inject<GetTodosService>()
    val getTodoCountsService by inject<GetTodoCountsService>()

    authenticate {
        get<TodoResources>(getTodosDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val response =
                getTodosService.getTodos(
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

        get<TodoResources.Counts>(getTodoCountsDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val response = getTodoCountsService.getTodoCounts(principal.userId)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        post<TodoResources>(createTodoDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<CreateTodoRequest>()
            val response = createTodoService.createTodo(principal.userId, request)

            call.respondSuccess(HttpStatusCode.Created, response)
        }

        put<TodoResources.ById>(updateTodoDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<UpdateTodoRequest>()
            val response = updateTodoService.updateTodo(principal.userId, resource.id, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        patch<TodoResources.ById>(patchTodoDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<PatchTodoRequest>()
            val response = patchTodoService.patchTodo(principal.userId, resource.id, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        put<TodoResources.ById.Completed>(completeTodoDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<CompleteTodoRequest>()
            val response = completeTodoService.completeTodo(principal.userId, resource.parent.id, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        delete<TodoResources.ById>(deleteTodoDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            deleteTodoService.deleteTodo(principal.userId, resource.id)

            call.respondSuccess(HttpStatusCode.OK)
        }
    }
}
