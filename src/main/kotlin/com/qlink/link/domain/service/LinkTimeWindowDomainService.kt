package com.qlink.link.domain.service

import com.qlink.link.domain.LinkTimeWindowPolicy
import com.qlink.link.dto.LinkTimeWindowsQuery
import kotlin.time.Instant

object LinkTimeWindowDomainService {
    fun query(now: Instant): LinkTimeWindowsQuery {
        val policy = LinkTimeWindowPolicy(now)
        return LinkTimeWindowsQuery(recentSince = policy.recentSince)
    }
}
