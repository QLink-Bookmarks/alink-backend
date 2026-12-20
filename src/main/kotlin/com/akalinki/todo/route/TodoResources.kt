package com.akalinki.todo.route

import com.akalinki.todo.dto.DEFAULT_TODO_SCROLL_SIZE
import io.ktor.resources.Resource

@Resource("/todos")
class TodoResources(
    val status: String? = null,
    val orderKey: String? = null,
    val order: String? = null,
    val cursor: String? = null,
    val size: Int = DEFAULT_TODO_SCROLL_SIZE,
    val isCompleted: Boolean? = null,
    val reminderAt: String? = null,
    val query: String? = null,
) {
    @Resource("counts")
    class Counts(
        val parent: TodoResources = TodoResources(),
    )

    @Resource("{id}")
    class ById(
        val parent: TodoResources = TodoResources(),
        val id: Long,
    ) {
        @Resource("completed")
        class Completed(
            val parent: ById,
        )
    }
}
