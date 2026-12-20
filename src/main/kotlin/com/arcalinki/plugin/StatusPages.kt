package com.arcalinki.plugin

import com.arcalinki.common.error.ApiExceptionHandler
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.ApiResponse
import com.arcalinki.common.response.ErrorDetail
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import kotlinx.coroutines.CancellationException
import org.koin.ktor.ext.inject

fun Application.configureStatusPages() {
    val apiExceptionHandler by inject<ApiExceptionHandler>()

    install(StatusPages, apiExceptionHandler.exceptionHandlerConfig)
}
