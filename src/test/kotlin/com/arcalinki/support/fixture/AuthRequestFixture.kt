package com.arcalinki.support.fixture

import com.arcalinki.auth.dto.AuthPlatform
import com.arcalinki.auth.dto.SignInRequest

object AuthRequestFixture {
    fun createKakaoSignInRequest(platform: AuthPlatform): SignInRequest =
        SignInRequest(
            provider = "kakao",
            token = RandomFixture.randomSentenceWithMax(50),
            platform = platform,
        )
}
