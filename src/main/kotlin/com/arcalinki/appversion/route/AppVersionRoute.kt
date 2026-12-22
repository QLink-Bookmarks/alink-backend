package com.arcalinki.appversion.route

import com.arcalinki.appversion.service.GetAppVersionService
import com.arcalinki.common.response.respondSuccess
import io.github.smiley4.ktoropenapi.resources.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.Route
import org.koin.ktor.ext.inject

fun Route.appVersionRoutes() {
    val getAppVersionService by inject<GetAppVersionService>()

    get<AppVersionResources.ById>(getAppVersionDocs()) { resource ->
        val response = getAppVersionService.getAppVersion(resource.id)
        call.respondSuccess(HttpStatusCode.OK, response)
    }
}
