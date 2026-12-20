@file:Suppress("ktlint:standard:filename")

package com.arcalinki.linkcontent.dto

import com.arcalinki.linkcontent.domain.CollectAction
import com.arcalinki.linkcontent.domain.CollectOutcome
import com.arcalinki.linkcontent.domain.ContentStatus
import com.arcalinki.linkcontent.domain.LinkContent

data class CollectPreparation(
    val action: CollectAction,
    val next: LinkContent?,
)

data class CollectResult(
    val status: ContentStatus?,
    val outcome: CollectOutcome,
    val host: String? = null,
    val cooldownSeconds: Int? = null,
)
