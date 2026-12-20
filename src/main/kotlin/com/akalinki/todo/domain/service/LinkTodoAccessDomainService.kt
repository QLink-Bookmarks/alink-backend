package com.akalinki.todo.domain.service

import com.akalinki.folder.domain.Folder
import com.akalinki.link.domain.Link

object LinkTodoAccessDomainService {
    fun isReadable(
        link: Link,
        folder: Folder?,
        isFolderMember: Boolean,
        userId: Long,
    ): Boolean = link.isOwnedBy(userId) || (folder?.isShared == true && isFolderMember)
}
