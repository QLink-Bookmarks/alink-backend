package com.akalinki.di

import com.akalinki.action.repository.ActionRepository
import com.akalinki.action.repository.DbActionRepository
import com.akalinki.ai.repository.AiJobFailureRepository
import com.akalinki.ai.repository.AiJobRepository
import com.akalinki.ai.repository.AiProviderRepository
import com.akalinki.ai.repository.AvailableModelRepository
import com.akalinki.ai.repository.DailyUsageRepository
import com.akalinki.ai.repository.DbAiJobFailureRepository
import com.akalinki.ai.repository.DbAiJobRepository
import com.akalinki.ai.repository.DbAiProviderRepository
import com.akalinki.ai.repository.DbAvailableModelRepository
import com.akalinki.ai.repository.DbDailyUsageRepository
import com.akalinki.ai.repository.DbPromptSpecOutputFieldRepository
import com.akalinki.ai.repository.DbPromptSpecRepository
import com.akalinki.ai.repository.DbPromptVariableRepository
import com.akalinki.ai.repository.DbUserProviderRepository
import com.akalinki.ai.repository.PromptSpecOutputFieldRepository
import com.akalinki.ai.repository.PromptSpecRepository
import com.akalinki.ai.repository.PromptVariableRepository
import com.akalinki.ai.repository.UserProviderRepository
import com.akalinki.auth.repository.AuthProviderRepository
import com.akalinki.auth.repository.DbAuthProviderRepository
import com.akalinki.auth.repository.DbRefreshTokenRepository
import com.akalinki.auth.repository.RefreshTokenRepository
import com.akalinki.bookmarkimport.repository.BookmarkImportRepository
import com.akalinki.bookmarkimport.repository.DbBookmarkImportRepository
import com.akalinki.device.repository.DbDeviceTokenRepository
import com.akalinki.device.repository.DeviceTokenRepository
import com.akalinki.folder.repository.DbFolderRepository
import com.akalinki.folder.repository.FolderRepository
import com.akalinki.foldermember.repository.DbFolderMemberRepository
import com.akalinki.foldermember.repository.FolderMemberRepository
import com.akalinki.link.repository.DbLinkRepository
import com.akalinki.link.repository.DbLinkViewRepository
import com.akalinki.link.repository.LinkRepository
import com.akalinki.link.repository.LinkViewRepository
import com.akalinki.linkcontent.repository.DbLinkContentRepository
import com.akalinki.linkcontent.repository.LinkContentRepository
import com.akalinki.notification.repository.DbNotificationRepository
import com.akalinki.notification.repository.NotificationRepository
import com.akalinki.post.repository.DbPostRepository
import com.akalinki.post.repository.PostRepository
import com.akalinki.user.repository.DbUserRepository
import com.akalinki.user.repository.UserRepository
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
