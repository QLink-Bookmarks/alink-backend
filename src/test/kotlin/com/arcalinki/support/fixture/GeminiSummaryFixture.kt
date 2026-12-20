package com.arcalinki.support.fixture

import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

class GeminiSummaryFixture(
    sourceAccess: String?,
) {
    val sourceUrl = RandomFixture.randomUrl()
    val summary = RandomFixture.randomSentenceWithMax(200)
    val usedTokens =
        RandomFixture
            .randomId()
            .toInt()
    val summaryJson =
        buildJsonObject {
            put("title", RandomFixture.randomSentenceWithMax(50))
            put("summary", summary)
            sourceAccess?.let { put("sourceAccess", it) }
        }.toString()

    fun envelope(
        status: String?,
        finishReason: String = "STOP",
    ): String =
        buildJsonObject {
            putJsonArray("candidates") {
                addJsonObject {
                    put("finishReason", finishReason)
                    putJsonObject("content") {
                        putJsonArray("parts") { addJsonObject { put("text", summaryJson) } }
                    }
                    status?.let {
                        putJsonObject("urlContextMetadata") {
                            putJsonArray("urlMetadata") {
                                addJsonObject {
                                    put("retrievedUrl", sourceUrl)
                                    put("urlRetrievalStatus", status)
                                }
                            }
                        }
                    }
                }
            }
        }.toString()
}
