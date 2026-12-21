package com.arcalinki.common.docs

import io.github.smiley4.ktoropenapi.config.RouteConfig

fun (RouteConfig.() -> Unit).deprecated(): RouteConfig.() -> Unit =
    {
        this@deprecated(this)
        deprecated = true
    }
