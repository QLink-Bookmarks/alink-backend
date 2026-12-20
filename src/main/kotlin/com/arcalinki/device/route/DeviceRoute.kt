package com.arcalinki.device.route

import com.arcalinki.auth.domain.JwtPrincipal
import com.arcalinki.common.response.respondSuccess
import com.arcalinki.device.dto.PutDeviceRequest
import com.arcalinki.device.service.DeleteDeviceService
import com.arcalinki.device.service.PutDeviceService
import io.github.smiley4.ktoropenapi.resources.delete
import io.github.smiley4.ktoropenapi.resources.put
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.routing.Route
import org.koin.ktor.ext.inject

fun Route.deviceRoutes() {
    val putDeviceService by inject<PutDeviceService>()
    val deleteDeviceService by inject<DeleteDeviceService>()

    authenticate {
        put<DeviceResources>(putDeviceDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<PutDeviceRequest>()
            val response = putDeviceService.putDevice(principal.userId, request)

            call.respondSuccess(HttpStatusCode.OK, response)
        }

        delete<DeviceResources.ByToken>(deleteDeviceDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()!!

            deleteDeviceService.deleteDevice(principal.userId, resource.token)

            call.respondSuccess(HttpStatusCode.OK)
        }
    }
}
