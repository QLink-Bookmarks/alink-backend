package com.akalinki.support.fixture

import com.akalinki.post.domain.Post
import com.akalinki.post.domain.PostType

object PostFixture {
    fun createRandomPostOf(
        authorId: Long,
        type: PostType = PostType.ANNOUNCEMENT,
        title: String = RandomFixture.randomSentenceWithMax(100),
        id: Long? = null,
    ): Post =
        Post(
            id = id,
            title = title,
            contents = RandomFixture.randomSentenceWithMax(200),
            type = type,
            authorId = authorId,
        )
}
