package com.akalinki.action.domain

enum class ActionStatus {
    ACTIVE,
    OVERDUE,
    COMPLETED,
    ;

    companion object {
        fun from(value: String): ActionStatus? =
            entries.firstOrNull {
                it.name
                    .equals(value, ignoreCase = true)
            }
    }
}
