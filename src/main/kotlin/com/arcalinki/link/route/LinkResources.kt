package com.arcalinki.link.route

import io.ktor.resources.Resource
import kotlinx.serialization.SerialName

@Resource("/links")
class LinkResources(
    val query: String? = null,
    val folderId: Long? = null,
    val isFavorite: Boolean? = null,
    val orderKey: String? = null,
    val order: String? = null,
    val cursor: String? = null,
    val size: Int = 15,
    val isPublic: Boolean? = null,
    val isRecent: Boolean? = null,
    val isFrequent: Boolean? = null,
    val isForgotten: Boolean? = null,
    val status: String? = null,
    val isOwner: Boolean? = null,
    val includeActions: Boolean? = null,
    @SerialName("includeTodos")
    val legacyIncludeActions: Boolean? = null,
) {
    @Resource("ai")
    class Ai(
        val parent: LinkResources = LinkResources(),
    )

    @Resource("version")
    class Version(
        val parent: LinkResources = LinkResources(),
    )

    @Resource("{id}")
    class ById(
        val parent: LinkResources = LinkResources(),
        val id: Long,
    ) {
        @Resource("privacy")
        class Privacy(
            val parent: ById,
        )

        @Resource("favorite")
        class Favorite(
            val parent: ById,
        )

        @Resource("views")
        class Views(
            val parent: ById,
        )

        @Resource("forgotten-exclusion")
        class ForgottenExclusion(
            val parent: ById,
        )

        @Resource("copy")
        class Copy(
            val parent: ById,
        )

        @Resource("todos")
        class LegacyActions(
            val parent: ById,
        )

        @Resource("actions")
        class Actions(
            val parent: ById,
        )
    }
}
