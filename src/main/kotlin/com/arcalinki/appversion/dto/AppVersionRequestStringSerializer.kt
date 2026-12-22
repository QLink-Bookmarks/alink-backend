package com.arcalinki.appversion.dto

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

internal object AppVersionRequestStringSerializer : KSerializer<String> by String.serializer() {
    override fun deserialize(decoder: Decoder): String {
        val value = (decoder as JsonDecoder).decodeJsonElement() as? JsonPrimitive
        return value
            ?.takeIf { it.isString }
            ?.content ?: throw SerializationException("Expected a JSON string")
    }
}
