package com.arcalinki.notification.route

import com.arcalinki.auth.domain.JwtPrincipal
import com.arcalinki.common.response.respondSuccess
import com.arcalinki.common.scroll.ScrollRequest
import com.arcalinki.notification.service.GetNotificationsService
import com.arcalinki.notification.service.GetUnreadNotificationCountService
import com.arcalinki.notification.service.ReadNotificationService
import io.github.smiley4.ktoropenapi.resources.get
import io.github.smiley4.ktoropenapi.resources.put
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import org.koin.ktor.ext.inject

fun Route.notificationRoutes() {
    val getNotificationsService by inject<GetNotificationsService>()
    val getUnreadNotificationCountService by inject<GetUnreadNotificationCountService>()
    val readNotificationService by inject<ReadNotificationService>()

    authenticate {
        get<NotificationResources>(getNotificationsDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val response =
                getNotificationsService.getNotifications(
                    loginId = principal.userId,
                    query = resource.query,
                    type = resource.type,
                    orderKey = resource.orderKey,
                    order = resource.order,
                    scrollRequest =
                        ScrollRequest(
                            cursor = resource.cursor,
                            size = resource.size,
                        ),
                )

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        get<NotificationResources.Unread>(getUnreadNotificationCountDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val response = getUnreadNotificationCountService.getUnreadCount(principal.userId)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        put<NotificationResources.ById.Read>(readNotificationDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            readNotificationService.readNotification(
                loginId = principal.userId,
                notificationId = resource.parent.id,
            )

            call.respondSuccess(HttpStatusCode.OK)
        }
    }
}
