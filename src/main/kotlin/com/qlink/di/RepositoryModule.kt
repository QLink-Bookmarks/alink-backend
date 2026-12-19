package com.qlink.di

import com.qlink.ai.repository.AiJobFailureRepository
import com.qlink.ai.repository.AiJobRepository
import com.qlink.ai.repository.AiProviderRepository
import com.qlink.ai.repository.AvailableModelRepository
import com.qlink.ai.repository.DailyUsageRepository
import com.qlink.ai.repository.DbAiJobFailureRepository
import com.qlink.ai.repository.DbAiJobRepository
import com.qlink.ai.repository.DbAiProviderRepository
import com.qlink.ai.repository.DbAvailableModelRepository
import com.qlink.ai.repository.DbDailyUsageRepository
import com.qlink.ai.repository.DbPromptSpecOutputFieldRepository
import com.qlink.ai.repository.DbPromptSpecRepository
import com.qlink.ai.repository.DbPromptVariableRepository
import com.qlink.ai.repository.DbUserProviderRepository
import com.qlink.ai.repository.PromptSpecOutputFieldRepository
import com.qlink.ai.repository.PromptSpecRepository
import com.qlink.ai.repository.PromptVariableRepository
import com.qlink.ai.repository.UserProviderRepository
import com.qlink.auth.repository.AuthProviderRepository
import com.qlink.auth.repository.DbAuthProviderRepository
import com.qlink.auth.repository.DbRefreshTokenRepository
import com.qlink.auth.repository.RefreshTokenRepository
import com.qlink.bookmarkimport.repository.BookmarkImportRepository
import com.qlink.bookmarkimport.repository.DbBookmarkImportRepository
import com.qlink.device.repository.DbDeviceTokenRepository
import com.qlink.device.repository.DeviceTokenRepository
import com.qlink.folder.repository.DbFolderRepository
import com.qlink.folder.repository.FolderRepository
import com.qlink.foldermember.repository.DbFolderMemberRepository
import com.qlink.foldermember.repository.FolderMemberRepository
import com.qlink.link.repository.DbLinkRepository
import com.qlink.link.repository.DbLinkViewRepository
import com.qlink.link.repository.LinkRepository
import com.qlink.link.repository.LinkViewRepository
import com.qlink.linkcontent.repository.DbLinkContentRepository
import com.qlink.linkcontent.repository.LinkContentRepository
import com.qlink.notification.repository.DbNotificationRepository
import com.qlink.notification.repository.NotificationRepository
import com.qlink.post.repository.DbPostRepository
import com.qlink.post.repository.PostRepository
import com.qlink.todo.repository.DbTodoRepository
import com.qlink.todo.repository.TodoRepository
import com.qlink.user.repository.DbUserRepository
import com.qlink.user.repository.UserRepository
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

        single<TodoRepository> {
            DbTodoRepository()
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
