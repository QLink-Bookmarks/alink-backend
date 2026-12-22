package com.arcalinki.appversion.route

import io.ktor.resources.Resource

@Resource("/app-versions")
class AppVersionResources {
    @Resource("{id}")
    class ById(
        val parent: AppVersionResources = AppVersionResources(),
        val id: String,
    )
}
