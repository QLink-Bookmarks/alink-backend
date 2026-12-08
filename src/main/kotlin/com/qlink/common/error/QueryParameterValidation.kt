package com.qlink.common.error

import io.ktor.server.application.ApplicationCall

fun readStrictBooleanQueryParameter(
    call: ApplicationCall,
    name: String,
    errorCode: ErrorCode,
): Boolean? {
    val values = call.request.queryParameters.getAll(name) ?: return null
    return values
        .singleOrNull()
        ?.toBooleanStrictOrNull()
        ?: throw BusinessException(errorCode)
}
