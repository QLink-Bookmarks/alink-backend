package com.akalinki.support.fixture

import com.akalinki.device.domain.DevicePlatform
import com.akalinki.device.domain.DeviceToken

object DeviceTokenFixture {
    fun createRandomValidDeviceToken(
        userId: Long = RandomFixture.randomId(),
        platform: DevicePlatform = DevicePlatform.NATIVE,
        token: String = randomDeviceToken(),
    ): DeviceToken =
        DeviceToken(
            userId = userId,
            platform = platform,
            token = token,
        )

    fun randomDeviceToken(): String = "device-token-${RandomFixture.randomId()}"
}
