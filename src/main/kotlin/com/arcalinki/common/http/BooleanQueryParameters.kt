package com.arcalinki.common.http

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import io.ktor.server.application.ApplicationCall

fun ApplicationCall.validateBooleanQueryParameter(
    value: Boolean?,
    name: String,
    errorCode: ErrorCode,
): Boolean? {
    if (value == null) return null

    if (request.queryParameters
            .getAll(name)
            ?.singleOrNull() != value.toString()
    ) {
        throw BusinessException(errorCode)
    }
    return value
}
