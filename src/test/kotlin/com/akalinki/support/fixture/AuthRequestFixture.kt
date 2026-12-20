package com.akalinki.support.fixture

import com.akalinki.auth.dto.AuthPlatform
import com.akalinki.auth.dto.SignInRequest

object AuthRequestFixture {
    fun createKakaoSignInRequest(platform: AuthPlatform): SignInRequest =
        SignInRequest(
            provider = "kakao",
            token = RandomFixture.randomSentenceWithMax(50),
            platform = platform,
        )
}
