package com.qlink.ai.domain

enum class AiOutputFieldType(
    val jsonType: String,
) {
    NUMBER("number"),
    INTEGER("integer"),
    STRING("string"),
    STRING_ARRAY("array"),
    OBJECT_ARRAY("array"),
}
