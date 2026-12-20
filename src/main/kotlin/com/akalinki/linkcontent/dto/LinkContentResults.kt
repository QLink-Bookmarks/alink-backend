@file:Suppress("ktlint:standard:filename")

package com.akalinki.linkcontent.dto

import com.akalinki.linkcontent.domain.CollectAction
import com.akalinki.linkcontent.domain.CollectOutcome
import com.akalinki.linkcontent.domain.ContentStatus
import com.akalinki.linkcontent.domain.LinkContent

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
