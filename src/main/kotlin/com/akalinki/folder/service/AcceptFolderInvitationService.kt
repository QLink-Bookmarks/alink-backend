package com.akalinki.folder.service

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.exceptions.JWTVerificationException
import com.auth0.jwt.exceptions.TokenExpiredException
import com.akalinki.common.error.BusinessException
import com.akalinki.common.error.ErrorCode
import com.akalinki.common.transaction.TransactionRunner
import com.akalinki.config.SecurityConfig
import com.akalinki.folder.dto.AcceptFolderInvitationRequest
import com.akalinki.folder.dto.AcceptFolderInvitationResponse
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.foldermember.domain.FolderMember
import com.akalinki.foldermember.repository.FolderMemberRepository
import com.akalinki.user.repository.UserRepository
import kotlin.time.Clock

class AcceptFolderInvitationService(
    private val tx: TransactionRunner,
    private val folderRepository: FolderRepository,
    private val folderMemberRepository: FolderMemberRepository,
    private val userRepository: UserRepository,
    private val securityConfig: SecurityConfig,
) {
    suspend fun acceptInvitation(
        loginId: Long,
        folderId: Long,
        request: AcceptFolderInvitationRequest,
    ): AcceptFolderInvitationResponse =
        tx.required {
            val user = userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.COMMON_BAD_REQUEST)
            val tokenFolderId = verifyInvitation(request.invitation)
            if (tokenFolderId != folderId) {
                throw BusinessException(ErrorCode.FOLDER_INVITATION_INVALID)
            }

            folderRepository.findById(folderId) ?: throw BusinessException(ErrorCode.FOLDER_NOT_FOUND)

            folderMemberRepository.insertIfAbsent(
                FolderMember.member(
                    folderId = folderId,
                    userId = loginId,
                    userName = user.nickname,
                    joinedAt =
                        Clock.System
                            .now(),
                ),
            )

            AcceptFolderInvitationResponse(folderId = folderId)
        }

    private fun verifyInvitation(invitation: String): Long {
        val payload =
            try {
                JWT
                    .require(Algorithm.HMAC256(securityConfig.jwtSecret))
                    .build()
                    .verify(invitation)
            } catch (exception: TokenExpiredException) {
                throw BusinessException(ErrorCode.FOLDER_INVITATION_EXPIRED, exception)
            } catch (exception: JWTVerificationException) {
                throw BusinessException(ErrorCode.FOLDER_INVITATION_INVALID, exception)
            }

        return payload.subject
            ?.toLongOrNull() ?: throw BusinessException(ErrorCode.FOLDER_INVITATION_INVALID)
    }
}
