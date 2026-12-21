package com.arcalinki.common.serialization

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonTransformingSerializer

abstract class LegacyJsonNamesSerializer<T : Any>(
    serializer: KSerializer<T>,
    private val legacyNames: Map<String, String>,
) : JsonTransformingSerializer<T>(serializer) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        (element as? JsonObject)
            ?.let { fields ->
                JsonObject(
                    legacyNames.entries.fold(fields.toMap()) { resolved, (name, legacyName) ->
                        val legacyValue = resolved[legacyName]
                        (resolved - legacyName).let { current ->
                            if (legacyValue == null || name in current) current else current + (name to legacyValue)
                        }
                    },
                )
            } ?: element
}
