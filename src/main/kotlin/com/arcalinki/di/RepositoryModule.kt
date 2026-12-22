package com.arcalinki.di

import com.arcalinki.action.repository.ActionRepository
import com.arcalinki.action.repository.DbActionRepository
import com.arcalinki.ai.repository.AiJobFailureRepository
import com.arcalinki.ai.repository.AiJobRepository
import com.arcalinki.ai.repository.AiProviderRepository
import com.arcalinki.ai.repository.AvailableModelRepository
import com.arcalinki.ai.repository.DailyUsageRepository
import com.arcalinki.ai.repository.DbAiJobFailureRepository
import com.arcalinki.ai.repository.DbAiJobRepository
import com.arcalinki.ai.repository.DbAiProviderRepository
import com.arcalinki.ai.repository.DbAvailableModelRepository
import com.arcalinki.ai.repository.DbDailyUsageRepository
import com.arcalinki.ai.repository.DbPromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.DbPromptSpecRepository
import com.arcalinki.ai.repository.DbPromptVariableRepository
import com.arcalinki.ai.repository.DbUserProviderRepository
import com.arcalinki.ai.repository.PromptSpecOutputFieldRepository
import com.arcalinki.ai.repository.PromptSpecRepository
import com.arcalinki.ai.repository.PromptVariableRepository
import com.arcalinki.ai.repository.UserProviderRepository
import com.arcalinki.appversion.repository.AppVersionRepository
import com.arcalinki.appversion.repository.DbAppVersionRepository
import com.arcalinki.auth.repository.AuthProviderRepository
import com.arcalinki.auth.repository.DbAuthProviderRepository
import com.arcalinki.auth.repository.DbRefreshTokenRepository
import com.arcalinki.auth.repository.RefreshTokenRepository
import com.arcalinki.bookmarkimport.repository.BookmarkImportRepository
import com.arcalinki.bookmarkimport.repository.DbBookmarkImportRepository
import com.arcalinki.device.repository.DbDeviceTokenRepository
import com.arcalinki.device.repository.DeviceTokenRepository
import com.arcalinki.folder.repository.DbFolderRepository
import com.arcalinki.folder.repository.FolderRepository
import com.arcalinki.foldermember.repository.DbFolderMemberRepository
import com.arcalinki.foldermember.repository.FolderMemberRepository
import com.arcalinki.link.repository.DbLinkRepository
import com.arcalinki.link.repository.DbLinkViewRepository
import com.arcalinki.link.repository.LinkRepository
import com.arcalinki.link.repository.LinkViewRepository
import com.arcalinki.linkcontent.repository.DbLinkContentRepository
import com.arcalinki.linkcontent.repository.LinkContentRepository
import com.arcalinki.notification.repository.DbNotificationRepository
import com.arcalinki.notification.repository.NotificationRepository
import com.arcalinki.post.repository.DbPostRepository
import com.arcalinki.post.repository.PostRepository
import com.arcalinki.user.repository.DbUserRepository
import com.arcalinki.user.repository.UserRepository
import org.koin.dsl.module

fun repositoryModule() =
    module {
        single<LinkRepository> {
            DbLinkRepository()
        }

        single<LinkViewRepository> {
            DbLinkViewRepository()
        }

        single<FolderRepository> {
            DbFolderRepository()
        }

        single<FolderMemberRepository> {
            DbFolderMemberRepository()
        }

        single<UserRepository> {
            DbUserRepository()
        }

        single<ActionRepository> {
            DbActionRepository()
        }

        single<NotificationRepository> {
            DbNotificationRepository()
        }

        single<PostRepository> {
            DbPostRepository()
        }

        single<AppVersionRepository> {
            DbAppVersionRepository()
        }

        single<DeviceTokenRepository> {
            DbDeviceTokenRepository()
        }

        single<AiProviderRepository> {
            DbAiProviderRepository()
        }
        single<PromptSpecRepository> {
            DbPromptSpecRepository()
        }
        single<PromptVariableRepository> {
            DbPromptVariableRepository()
        }
        single<PromptSpecOutputFieldRepository> {
            DbPromptSpecOutputFieldRepository()
        }

        single<AvailableModelRepository> {
            DbAvailableModelRepository()
        }

        single<UserProviderRepository> {
            DbUserProviderRepository()
        }

        single<AiJobRepository> {
            DbAiJobRepository()
        }

        single<AiJobFailureRepository> {
            DbAiJobFailureRepository()
        }

        single<DailyUsageRepository> {
            DbDailyUsageRepository()
        }

        single<AuthProviderRepository> {
            DbAuthProviderRepository()
        }

        single<RefreshTokenRepository> {
            DbRefreshTokenRepository()
        }

        single<BookmarkImportRepository> {
            DbBookmarkImportRepository()
        }

        single<LinkContentRepository> {
            DbLinkContentRepository()
        }
    }
