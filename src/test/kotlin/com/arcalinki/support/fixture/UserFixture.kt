package com.arcalinki.support.fixture

import com.arcalinki.auth.domain.Role
import com.arcalinki.user.domain.User
import com.arcalinki.user.domain.UserEntryScreen

object UserFixture {
    fun createRandomValidUser(
        allowsReminder: Boolean = true,
        entryScreen: UserEntryScreen = UserEntryScreen.HOME,
        isForgottenExclusionConfirmSkipped: Boolean = false,
    ): User =
        User(
            id = RandomFixture.randomId(),
            username = "user-${RandomFixture.randomId()}",
            nickname = RandomFixture.randomSentenceWithMax(50),
            avatarUrl = RandomFixture.randomUrl(),
            avatarEmoji = RandomFixture.randomEmoji(),
            allowsReminder = allowsReminder,
            entryScreen = entryScreen,
            isForgottenExclusionConfirmSkipped = isForgottenExclusionConfirmSkipped,
        )

    fun createRandomValidSuperAdmin(): User = createRandomValidUser().copyForTestRole(role = Role.SUPER_ADMIN)
}

fun User.copyForTestRole(role: Role): User =
    User(
        id = id,
        username = username,
        nickname = nickname,
        role = role,
        avatarUrl = avatarUrl,
        avatarEmoji = avatarEmoji,
        theme = theme,
        accent = accent,
        allowsReminder = allowsReminder,
        defaultAiProviderId = defaultAiProviderId,
        defaultModelId = defaultModelId,
        createdAt = createdAt,
        updatedAt = updatedAt,
        entryScreen = entryScreen,
        isForgottenExclusionConfirmSkipped = isForgottenExclusionConfirmSkipped,
    )
