package com.qlink.todo.domain

import com.qlink.common.collection.isDistinct
import com.qlink.common.error.ErrorCode
import com.qlink.common.error.requireTrue

class TodoChangeTargets(
    val updateIds: List<Long>,
    val deleteIds: List<Long>,
) {
    init {
        (updateIds + deleteIds).isDistinct().requireTrue(ErrorCode.TODO_DUPLICATE_ID)
    }
}
