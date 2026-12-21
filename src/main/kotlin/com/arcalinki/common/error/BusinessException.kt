package com.arcalinki.common.error

class BusinessException(
    val errorCode: ErrorCode,
    cause: Throwable? = null,
    val target: String? = null,
) : RuntimeException(errorCode.message, cause)
