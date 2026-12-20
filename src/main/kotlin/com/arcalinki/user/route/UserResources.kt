package com.arcalinki.user.route

import io.ktor.resources.Resource

@Resource("/users")
class UserResources {
    @Resource("me")
    class Me(
        val parent: UserResources = UserResources(),
    ) {
        @Resource("home")
        class Home(
            val parent: Me = Me(),
        )

        @Resource("settings")
        class Settings(
            val parent: Me = Me(),
        )

        @Resource("agreements")
        class Agreements(
            val parent: Me = Me(),
        )
    }
}
