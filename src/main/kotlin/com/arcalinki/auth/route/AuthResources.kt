package com.arcalinki.auth.route

import io.ktor.resources.Resource

@Resource("/auth")
class AuthResources {
    @Resource("admin")
    class Admin(
        val parent: AuthResources = AuthResources(),
    ) {
        @Resource("sign")
        class Sign(
            val parent: Admin = Admin(),
        )

        @Resource("token/refresh")
        class Refresh(
            val parent: Admin = Admin(),
        )

        @Resource("signout")
        class Signout(
            val parent: Admin = Admin(),
        )
    }

    @Resource("sign")
    class Sign(
        val parent: AuthResources = AuthResources(),
    )

    @Resource("signout")
    class Signout(
        val parent: AuthResources = AuthResources(),
    )

    @Resource("connection")
    class Connection(
        val parent: AuthResources = AuthResources(),
    )

    @Resource("token")
    class Token(
        val parent: AuthResources = AuthResources(),
    ) {
        @Resource("refresh")
        class Refresh(
            val parent: Token = Token(),
        ) {
            @Resource("web")
            class Web(
                val parent: Refresh = Refresh(),
            )

            @Resource("native")
            class Native(
                val parent: Refresh = Refresh(),
            )
        }
    }
}
