package com.qlink.common.http

import com.qlink.common.error.BusinessException
import com.qlink.common.error.ErrorCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.hooks.CallSetup
import io.ktor.server.routing.Route

fun ApplicationCall.validateBooleanQueryParameter(
    value: Boolean?,
    name: String,
    errorCode: ErrorCode,
): Boolean? {
    if (value == null) return null

    if (request.queryParameters.getAll(name)?.singleOrNull() != value.toString()) {
        throw BusinessException(errorCode)
    }
    return value
}

fun Route.rejectValuelessBooleanQueryParameter(
    name: String,
    errorCode: ErrorCode,
) {
    install(
        createRouteScopedPlugin("RejectValuelessBooleanQueryParameter") {
            on(CallSetup) { call ->
                val values = call.request.queryParameters.getAll(name)
                if (values?.isEmpty() == true) {
                    throw BusinessException(errorCode)
                }
            }
        },
    )
}
