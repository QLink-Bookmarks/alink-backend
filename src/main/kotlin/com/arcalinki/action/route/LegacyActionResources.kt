package com.arcalinki.action.route

import com.arcalinki.action.dto.DEFAULT_ACTION_SCROLL_SIZE
import io.ktor.resources.Resource

@Resource("/todos")
class LegacyActionResources(
    val status: String? = null,
    val orderKey: String? = null,
    val order: String? = null,
    val cursor: String? = null,
    val size: Int = DEFAULT_ACTION_SCROLL_SIZE,
    val isCompleted: Boolean? = null,
    val reminderAt: String? = null,
    val query: String? = null,
) {
    @Resource("counts")
    class Counts(
        val parent: LegacyActionResources = LegacyActionResources(),
    )

    @Resource("{id}")
    class ById(
        val parent: LegacyActionResources = LegacyActionResources(),
        val id: Long,
    ) {
        @Resource("completed")
        class Completed(
            val parent: ById,
        )
    }
}
