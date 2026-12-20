package com.arcalinki.push.client

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.device.domain.DevicePlatform

class PushNotificationSenderRouter(
    senders: List<PushNotificationSender>,
) {
    private val sendersByPlatform: Map<DevicePlatform, PushNotificationSender> = senders.associateBy { it.platform }

    fun findByPlatform(platform: DevicePlatform): PushNotificationSender =
        sendersByPlatform[platform] ?: throw BusinessException(ErrorCode.PUSH_PLATFORM_NOT_SUPPORTED)
}
