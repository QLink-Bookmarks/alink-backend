package com.arcalinki.folder.service

import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireFalse
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.folder.domain.FolderDeletionOptions
import com.arcalinki.folder.domain.service.FolderDeleteTargetDomainService
import com.arcalinki.folder.domain.service.FolderDeletionDomainService
import com.arcalinki.folder.dto.FolderDeletionResult
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.notification.domain.NotificationContext
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.notification.worker.TaskScheduler
import com.arcalinki.user.repository.UserRepository
import kotlin.time.Clock

class DeleteFolderService(
    private val tx: TransactionRunner,
    private val folderRepository: FolderRepository,
    private val linkRepository: LinkRepository,
    private val userRepository: UserRepository,
    private val folderMemberRepository: FolderMemberRepository,
    private val actionRepository: ActionRepository,
    private val notificationRepository: NotificationRepository,
    private val taskScheduler: TaskScheduler,
) {
    suspend fun deleteFolder(
        loginId: Long,
        folderId: Long,
        onDelete: String?,
        targetFolderId: Long? = null,
    ) {
        val result =
            tx.required {
                userRepository
                    .emptyById(loginId)
                    .requireFalse(ErrorCode.FOLDER_OWNER_NOT_FOUND)

                val discoveredSource =
                    folderRepository.findById(folderId)
                        ?: return@required FolderDeletionResult(cancelNotificationIds = emptyList())
                discoveredSource.validateOwner(loginId)
                val options = FolderDeletionOptions.from(onDelete = onDelete, targetFolderId = targetFolderId)

                val folders =
                    folderRepository
                        .findAllByIdsForUpdate(
                            listOfNotNull(folderId, options.targetFolderId)
                                .distinct()
                                .sorted(),
                        ).associateBy { it.id!! }
                val source =
                    folders[folderId]
                        ?: return@required FolderDeletionResult(cancelNotificationIds = emptyList())
                source.validateOwner(loginId)
                options.targetFolderId?.let { targetId ->
                    source.validateMoveTarget(targetId)
                    val target = folders[targetId] ?: throw BusinessException(ErrorCode.FOLDER_DELETE_TARGET_NOT_FOUND)
                    val member =
                        folderMemberRepository.findByFolderIdAndUserIdForUpdate(
                            folderId = targetId,
                            userId = loginId,
                        )
                    FolderDeleteTargetDomainService.validateWritable(
                        target = target,
                        member = member,
                        loginId = loginId,
                    )
                }

                val links = linkRepository.findAllByFolderIdForUpdate(folderId)
                val plan =
                    FolderDeletionDomainService.plan(
                        source = source,
                        links = links,
                        callerId = loginId,
                        options = options,
                    )
                val actions = actionRepository.findAllByLinkIdsForUpdate(plan.deleteLinkIds)
                val cancelNotificationIds =
                    notificationRepository.deletePendingByContextIds(
                        context = NotificationContext.ACTION,
                        ids = actions.map { it.id!! },
                    )
                val now =
                    Clock.System
                        .now()
                linkRepository.assignFolderByIds(
                    linkIds = plan.moveLinkIds,
                    folderId = options.targetFolderId,
                    now = now,
                    preservePublication = source.isPublished && folders[options.targetFolderId]?.isPublished == true,
                )
                linkRepository.assignFolderByIds(linkIds = plan.detachLinkIds, folderId = null, now = now)
                linkRepository.deleteAllByIds(plan.deleteLinkIds)
                folderRepository.deleteById(folderId)
                FolderDeletionResult(cancelNotificationIds = cancelNotificationIds)
            }
        result.cancelNotificationIds
            .forEach(taskScheduler::cancel)
    }
}
