package com.akalinki.auth.service

import com.akalinki.auth.dto.WebAuthTokenResponse
import com.akalinki.auth.dto.WebAuthTokenResult

class RefreshWebAuthTokenService(
    private val refreshAuthTokenService: RefreshAuthTokenService,
) {
    suspend fun refresh(refreshToken: String?): WebAuthTokenResult =
        refreshAuthTokenService.refresh(refreshToken).let { rotated ->
            WebAuthTokenResult(
                response = WebAuthTokenResponse(accessToken = rotated.accessToken),
                cookie = rotated.refreshToken,
            )
        }
}
