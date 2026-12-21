package com.arcalinki.action.domain.service

import com.arcalinki.folder.domain.Folder
import com.arcalinki.link.domain.Link

object LinkActionAccessDomainService {
    fun isReadable(
        link: Link,
        folder: Folder?,
        isFolderMember: Boolean,
        userId: Long,
    ): Boolean = link.isOwnedBy(userId) || (folder?.isShared == true && isFolderMember)
}
