package com.arcalinki.link.domain

enum class LinkStatus(
    val description: String,
) {
    G("Generating"),
    A("AI Generated"),
    C("Created"),
    F("Failed"),
    ;

    companion object {
        fun from(value: String): LinkStatus? =
            entries.firstOrNull {
                it.name
                    .equals(value, ignoreCase = true)
            }
    }
}
