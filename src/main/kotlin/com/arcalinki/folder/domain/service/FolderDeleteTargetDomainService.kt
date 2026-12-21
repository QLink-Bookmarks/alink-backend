package com.arcalinki.folder.domain.service

import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import com.arcalinki.folder.domain.Folder
import com.arcalinki.foldermember.domain.FolderMember

object FolderDeleteTargetDomainService {
    fun validateWritable(
        target: Folder,
        member: FolderMember?,
        loginId: Long,
    ) {
        val memberCanWrite =
            member
                ?.takeIf { it.folderId == target.id && it.userId == loginId }
                ?.canWriteLink() == true
        target
            .isLinkWritableBy(userId = loginId, memberCanWrite = memberCanWrite)
            .requireTrue(ErrorCode.FOLDER_DELETE_TARGET_ACCESS_DENIED)
    }
}
