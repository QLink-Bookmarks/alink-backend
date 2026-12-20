package com.akalinki.action.domain.service

import com.akalinki.folder.domain.Folder
import com.akalinki.link.domain.Link

object LinkActionAccessDomainService {
    fun isReadable(
        link: Link,
        folder: Folder?,
        isFolderMember: Boolean,
        userId: Long,
    ): Boolean = link.isOwnedBy(userId) || (folder?.isShared == true && isFolderMember)
}
