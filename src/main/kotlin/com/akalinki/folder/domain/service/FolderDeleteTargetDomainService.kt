package com.akalinki.folder.domain.service

import com.akalinki.common.error.ErrorCode
import com.akalinki.common.error.requireTrue
import com.akalinki.folder.domain.Folder
import com.akalinki.foldermember.domain.FolderMember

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
