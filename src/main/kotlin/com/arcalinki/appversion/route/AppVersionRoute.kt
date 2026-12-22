package com.arcalinki.appversion.route

import com.arcalinki.appversion.dto.PutAppVersionRequest
import com.arcalinki.appversion.service.GetAppVersionService
import com.arcalinki.appversion.service.GetAppVersionsService
import com.arcalinki.appversion.service.PutAppVersionService
import com.arcalinki.auth.domain.JwtPrincipal
import com.arcalinki.common.response.respondSuccess
import io.github.smiley4.ktoropenapi.resources.get
import io.github.smiley4.ktoropenapi.resources.put
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.routing.Route
import org.koin.ktor.ext.inject

fun Route.appVersionRoutes() {
    val getAppVersionService by inject<GetAppVersionService>()
    val getAppVersionsService by inject<GetAppVersionsService>()
    val putAppVersionService by inject<PutAppVersionService>()

    get<AppVersionResources.ById>(getAppVersionDocs()) { resource ->
        val response = getAppVersionService.getAppVersion(resource.id)
        call.respondSuccess(HttpStatusCode.OK, response)
    }

    authenticate {
        get<AppVersionResources>(getAppVersionsDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val response = getAppVersionsService.getAppVersions(principal.userId)
            call.respondSuccess(HttpStatusCode.OK, response)
        }

        put<AppVersionResources.ById>(putAppVersionDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<PutAppVersionRequest>()
            putAppVersionService.putAppVersion(loginId = principal.userId, id = resource.id, request = request)
            call.respondSuccess(HttpStatusCode.OK)
        }
    }
}
