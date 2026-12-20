package com.akalinki.plugin

import com.akalinki.action.route.actionRoutes
import com.akalinki.ai.route.aiRoutes
import com.akalinki.auth.domain.JwtPrincipal
import com.akalinki.auth.domain.Role
import com.akalinki.auth.route.authRoutes
import com.akalinki.bookmarkimport.route.importRoutes
import com.akalinki.device.route.deviceRoutes
import com.akalinki.folder.route.folderRoutes
import com.akalinki.image.route.imageRoutes
import com.akalinki.link.route.linkPreviewRoutes
import com.akalinki.link.route.linkRoutes
import com.akalinki.notification.route.notificationRoutes
import com.akalinki.post.route.postRoutes
import com.akalinki.user.route.userRoutes
import io.github.smiley4.ktoropenapi.route
import io.ktor.http.HttpHeaders
import io.ktor.http.content.OutgoingContent
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.hooks.CallSetup
import io.ktor.server.auth.principal
import io.ktor.server.response.ApplicationSendPipeline
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.util.AttributeKey

private val ApiRouteCall = AttributeKey<Unit>("ApiRouteCall")

private val ROOT_MESSAGE =
    """
    Hello AkaLinki! Please find details from below.
    OpenAPI: /openapi
    Redoc: /redoc

    I would be glad if my service may help you, but kindly move back if you are trying something bad with my service :(
    """.trimIndent()

fun Application.configureRouting() {
    sendPipeline.intercept(ApplicationSendPipeline.After) {
        val headers = context.response.headers
        val contentHeaders = (subject as? OutgoingContent)?.headers
        if (context.attributes
                .contains(ApiRouteCall) &&
            !headers.contains(HttpHeaders.CacheControl) &&
            contentHeaders?.contains(HttpHeaders.CacheControl) != true
        ) {
            headers.append(HttpHeaders.CacheControl, "private, no-cache")
        }
    }

    routing {
        get("/") {
            call.respondText(ROOT_MESSAGE)
        }
        get("/health") {
            call.respond(mapOf("status" to "HEALTHY"))
        }

        route("/api") {
            install(
                createRouteScopedPlugin("ApiCacheControl") {
                    on(CallSetup) { call ->
                        call.attributes
                            .put(ApiRouteCall, Unit)
                    }
                },
            )
            aiRoutes()
            authRoutes()
            deviceRoutes()
            folderRoutes()
            imageRoutes()
            importRoutes()
            linkRoutes()
            linkPreviewRoutes()
            notificationRoutes()
            postRoutes()
            actionRoutes()
            userRoutes()
        }
    }
}

fun ApplicationCall.jwtPrincipalOrGuest(): JwtPrincipal =
    principal<JwtPrincipal>() ?: JwtPrincipal(userId = 0, role = Role.GUEST)
