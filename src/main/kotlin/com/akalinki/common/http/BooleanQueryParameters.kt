package com.akalinki.common.http

import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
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
