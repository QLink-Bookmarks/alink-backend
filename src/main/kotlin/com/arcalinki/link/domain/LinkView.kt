package com.arcalinki.link.domain

import kotlin.time.Instant

class LinkView(
    val id: Long? = null,
    val linkId: Long,
    val userId: Long,
    val viewedAt: Instant,
)
