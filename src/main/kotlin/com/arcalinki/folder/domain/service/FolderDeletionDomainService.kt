package com.arcalinki.folder.domain.service

import com.arcalinki.folder.domain.Folder
import com.arcalinki.folder.domain.FolderDeleteOption
import com.arcalinki.folder.domain.FolderDeletionOptions
import com.arcalinki.folder.dto.FolderDeletionPlan
import com.arcalinki.link.domain.Link

object FolderDeletionDomainService {
    fun plan(
        source: Folder,
        links: List<Link>,
        callerId: Long,
        options: FolderDeletionOptions,
    ): FolderDeletionPlan {
        val (ownedLinks, remainingLinks) = links.partition { it.isOwnedBy(callerId) }
        val callerLinks = ownedLinks.map { it.id!! }
        val otherLinks = remainingLinks.map { it.id!! }
        return when (options.option) {
            FolderDeleteOption.NULL -> {
                FolderDeletionPlan(
                    deleteLinkIds = emptyList(),
                    moveLinkIds = emptyList(),
                    detachLinkIds = links.map { it.id!! },
                )
            }

            FolderDeleteOption.CASCADE -> {
                FolderDeletionPlan(
                    deleteLinkIds = if (source.isShared) links.map { it.id!! } else callerLinks,
                    moveLinkIds = emptyList(),
                    detachLinkIds = if (source.isShared) emptyList() else otherLinks,
                )
            }

            FolderDeleteOption.MOVE -> {
                FolderDeletionPlan(
                    deleteLinkIds = emptyList(),
                    moveLinkIds = callerLinks,
                    detachLinkIds = otherLinks,
                )
            }
        }
    }
}
