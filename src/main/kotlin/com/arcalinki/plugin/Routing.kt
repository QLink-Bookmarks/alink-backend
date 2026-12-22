package com.arcalinki.plugin

import com.arcalinki.action.route.actionRoutes
import com.arcalinki.ai.route.aiRoutes
import com.arcalinki.appversion.route.appVersionRoutes
import com.arcalinki.auth.domain.JwtPrincipal
import com.arcalinki.auth.domain.Role
import com.arcalinki.auth.route.authRoutes
import com.arcalinki.bookmarkimport.route.importRoutes
import com.arcalinki.device.route.deviceRoutes
import com.arcalinki.folder.route.folderRoutes
import com.arcalinki.image.route.imageRoutes
import com.arcalinki.link.route.linkPreviewRoutes
import com.arcalinki.link.route.linkRoutes
import com.arcalinki.notification.route.notificationRoutes
import com.arcalinki.post.route.postRoutes
import com.arcalinki.user.route.userRoutes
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
    Hello ArcaLinki! Please find details from below.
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
            appVersionRoutes()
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
