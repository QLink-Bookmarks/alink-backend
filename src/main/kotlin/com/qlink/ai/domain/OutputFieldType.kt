package com.qlink.ai.domain

enum class OutputFieldType(
    val jsonType: String,
) {
    NUMBER("number"),
    INTEGER("integer"),
    STRING("string"),
    STRING_ARRAY("array"),
    OBJECT_ARRAY("array"),
}
