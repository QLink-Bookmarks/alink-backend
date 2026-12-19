package com.qlink.di

import com.qlink.ai.service.AiAdminValidator
import com.qlink.ai.service.CreateAiProviderService
import com.qlink.ai.service.CreateAvailableModelService
import com.qlink.ai.service.GetAiDailyUsagesService
import com.qlink.ai.service.GetAiProviderModelsService
import com.qlink.ai.service.GetAiProviderService
import com.qlink.ai.service.GetAiProvidersService
import com.qlink.ai.service.GetAiSharedKeyService
import com.qlink.ai.service.GetCommonPromptVariablesService
import com.qlink.ai.service.GetPromptSpecsService
import com.qlink.ai.service.PutAiSharedKeyService
import com.qlink.ai.service.PutAiUserProviderService
import com.qlink.ai.service.UpdateAiProviderActiveService
import com.qlink.ai.service.UpdateAiProviderService
import com.qlink.ai.service.UpdateAvailableModelActiveService
import com.qlink.ai.service.UpdateAvailableModelService
import com.qlink.ai.service.UpdateCommonPromptVariablesService
import com.qlink.ai.service.UpdateLinkAiSummaryService
import com.qlink.ai.service.UpdatePromptSpecService
import com.qlink.auth.service.AuthTokenService
import com.qlink.auth.service.ConnectAuthProviderService
import com.qlink.auth.service.RandomUserNameGenerator
import com.qlink.auth.service.RefreshAuthTokenService
import com.qlink.auth.service.RefreshNativeAuthTokenService
import com.qlink.auth.service.RefreshWebAuthTokenService
import com.qlink.auth.service.SignInAdminService
import com.qlink.auth.service.SignInService
import com.qlink.auth.service.SignOutService
import com.qlink.bookmarkimport.service.CreateImportPreviewService
import com.qlink.bookmarkimport.service.CreateImportReversalService
import com.qlink.bookmarkimport.service.CreateImportService
import com.qlink.bookmarkimport.service.GetImportDetailService
import com.qlink.bookmarkimport.service.GetImportReversalPreviewService
import com.qlink.bookmarkimport.service.GetImportsService
import com.qlink.device.service.DeleteDeviceService
import com.qlink.device.service.PutDeviceService
import com.qlink.folder.service.AcceptFolderInvitationService
import com.qlink.folder.service.CreateFolderInvitationService
import com.qlink.folder.service.CreateFolderService
import com.qlink.folder.service.DeleteFolderMemberService
import com.qlink.folder.service.DeleteFolderService
import com.qlink.folder.service.FolderAccessValidator
import com.qlink.folder.service.GetFolderMembersService
import com.qlink.folder.service.GetFolderService
import com.qlink.folder.service.GetFoldersService
import com.qlink.folder.service.SetFolderPrivacyService
import com.qlink.folder.service.TransferFolderOwnerService
import com.qlink.folder.service.UpdateFolderService
import com.qlink.image.service.UploadImageService
import com.qlink.link.service.CopyLinkService
import com.qlink.link.service.CreateLinkPreviewService
import com.qlink.link.service.CreateLinkService
import com.qlink.link.service.DeleteLinkService
import com.qlink.link.service.GetLinkDetailService
import com.qlink.link.service.GetLinkVersionService
import com.qlink.link.service.GetLinksService
import com.qlink.link.service.PatchLinkService
import com.qlink.link.service.RecordLinkViewService
import com.qlink.link.service.SetLinkFavoriteService
import com.qlink.link.service.SetLinkForgottenExclusionService
import com.qlink.link.service.SetLinkPrivacyService
import com.qlink.link.service.UpdateLinkService
import com.qlink.notification.service.GetNotificationsService
import com.qlink.notification.service.GetUnreadNotificationCountService
import com.qlink.notification.service.ReadNotificationService
import com.qlink.notification.service.ScheduleTodoNotificationService
import com.qlink.notification.service.SendAnnouncementService
import com.qlink.post.service.CreatePostService
import com.qlink.post.service.DeletePostService
import com.qlink.post.service.GetPostService
import com.qlink.post.service.GetPostsService
import com.qlink.post.service.UpdatePostService
import com.qlink.todo.service.CompleteTodoService
import com.qlink.todo.service.CreateTodoService
import com.qlink.todo.service.DeleteTodoService
import com.qlink.todo.service.GetLinkTodosService
import com.qlink.todo.service.GetTodoCountsService
import com.qlink.todo.service.GetTodosService
import com.qlink.todo.service.PatchLinkTodosService
import com.qlink.todo.service.PatchTodoService
import com.qlink.todo.service.UpdateTodoService
import com.qlink.user.service.DeleteAccountService
import com.qlink.user.service.GetMyHomeService
import com.qlink.user.service.GetMyProfileService
import com.qlink.user.service.GetMySettingsService
import com.qlink.user.service.UpdateMyAgreementsService
import com.qlink.user.service.UpdateMyProfileService
import com.qlink.user.service.UpdateMySettingsService
import org.koin.dsl.module
import org.slf4j.LoggerFactory

fun serviceModule() =
    module {
        single {
            CreateAvailableModelService(
                tx = get(),
                adminValidator = get(),
                aiProviderRepository = get(),
                availableModelRepository = get(),
            )
        }
        single {
            UpdateAvailableModelService(tx = get(), adminValidator = get(), availableModelRepository = get())
        }
        single {
            UpdateAvailableModelActiveService(tx = get(), adminValidator = get(), availableModelRepository = get())
        }
        single {
            GetAiProviderService(
                tx = get(),
                adminValidator = get(),
                aiProviderRepository = get(),
                availableModelRepository = get(),
                aiClientRouter = get(),
            )
        }
        single {
            GetAiSharedKeyService(
                tx = get(),
                adminValidator = get(),
                aiProviderRepository = get(),
                userProviderRepository = get(),
                apiKeyCipher = get(),
            )
        }
        single {
            PutAiSharedKeyService(
                tx = get(),
                adminValidator = get(),
                aiProviderRepository = get(),
                userProviderRepository = get(),
                aiClientRouter = get(),
                apiKeyCipher = get(),
            )
        }
        single {
            GetAiDailyUsagesService(tx = get(), adminValidator = get(), dailyUsageRepository = get())
        }
        single {
            AiAdminValidator(userRepository = get())
        }
        single {
            GetPromptSpecsService(tx = get(), adminValidator = get(), promptSpecRepository = get())
        }
        single {
            GetCommonPromptVariablesService(tx = get(), adminValidator = get(), promptVariableRepository = get())
        }
        single {
            UpdatePromptSpecService(
                tx = get(),
                adminValidator = get(),
                promptSpecRepository = get(),
                promptVariableRepository = get(),
                aiProviderRepository = get(),
                promptSpecOutputFieldRepository = get(),
            )
        }
        single {
            UpdateCommonPromptVariablesService(
                tx = get(),
                adminValidator = get(),
                promptVariableRepository = get(),
                promptSpecRepository = get(),
            )
        }
        single {
            CreateAiProviderService(tx = get(), adminValidator = get(), aiProviderRepository = get())
        }
        single {
            UpdateAiProviderService(tx = get(), adminValidator = get(), aiProviderRepository = get())
        }
        single {
            UpdateAiProviderActiveService(
                tx = get(),
                adminValidator = get(),
                aiProviderRepository = get(),
                aiClientRouter = get(),
            )
        }
        single {
            SignInAdminService(
                tx = get(),
                userRepository = get(),
                authProviderRepository = get(),
                refreshTokenRepository = get(),
                googleClient = get(),
                authTokenService = get(),
            )
        }
        single {
            CreateLinkPreviewService(
                tx = get(),
                userRepository = get(),
                previewClient = get(),
                urlResolver = get(),
            )
        }

        single {
            AuthTokenService(
                securityConfig = get(),
            )
        }

        single {
            RandomUserNameGenerator()
        }

        single {
            SignInService(
                tx = get(),
                userRepository = get(),
                authProviderRepository = get(),
                refreshTokenRepository = get(),
                authResourceClientRouter = get(),
                authTokenService = get(),
                randomUserNameGenerator = get(),
                folderRepository = get(),
                linkRepository = get(),
                linkContentRepository = get(),
            )
        }

        single {
            RefreshAuthTokenService(
                tx = get(),
                userRepository = get(),
                refreshTokenRepository = get(),
                authTokenService = get(),
            )
        }

        single { RefreshWebAuthTokenService(refreshAuthTokenService = get()) }

        single { RefreshNativeAuthTokenService(refreshAuthTokenService = get()) }

        single {
            ConnectAuthProviderService(
                tx = get(),
                userRepository = get(),
                authProviderRepository = get(),
                authResourceClientRouter = get(),
            )
        }

        single {
            SignOutService(
                tx = get(),
                userRepository = get(),
                refreshTokenRepository = get(),
            )
        }

        single {
            GetMyHomeService(
                tx = get(),
                userRepository = get(),
                linkRepository = get(),
                todoRepository = get(),
            )
        }

        single {
            GetMyProfileService(
                tx = get(),
                userRepository = get(),
            )
        }

        single {
            GetMySettingsService(
                tx = get(),
                userRepository = get(),
                aiProviderRepository = get(),
                availableModelRepository = get(),
                authProviderRepository = get(),
            )
        }

        single {
            UpdateMyProfileService(
                tx = get(),
                userRepository = get(),
            )
        }

        single {
            DeleteAccountService(
                tx = get(),
                userRepository = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
            )
        }

        single {
            UpdateMySettingsService(
                tx = get(),
                userRepository = get(),
                aiProviderRepository = get(),
                availableModelRepository = get(),
            )
        }

        single {
            UpdateMyAgreementsService(
                tx = get(),
                userRepository = get(),
            )
        }

        single {
            GetAiProvidersService(
                tx = get(),
                aiProviderRepository = get(),
                adminValidator = get(),
                aiClientRouter = get(),
            )
        }

        single {
            GetAiProviderModelsService(
                tx = get(),
                userRepository = get(),
                userProviderRepository = get(),
                aiProviderRepository = get(),
                availableModelRepository = get(),
            )
        }

        single {
            PutAiUserProviderService(
                tx = get(),
                userRepository = get(),
                aiProviderRepository = get(),
                userProviderRepository = get(),
                aiClientRouter = get(),
                apiKeyCipher = get(),
            )
        }

        single {
            PutDeviceService(
                tx = get(),
                userRepository = get(),
                deviceTokenRepository = get(),
            )
        }

        single {
            DeleteDeviceService(
                tx = get(),
                userRepository = get(),
                deviceTokenRepository = get(),
            )
        }

        single {
            FolderAccessValidator(folderRepository = get(), folderMemberRepository = get())
        }

        single {
            CreateFolderService(
                tx = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
                userRepository = get(),
            )
        }

        single {
            GetFoldersService(
                tx = get(),
                folderRepository = get(),
                userRepository = get(),
            )
        }

        single {
            SetFolderPrivacyService(
                tx = get(),
                userRepository = get(),
                folderRepository = get(),
                linkRepository = get(),
            )
        }

        single {
            GetFolderService(
                tx = get(),
                folderRepository = get(),
                folderAccessValidator = get(),
            )
        }

        single {
            UpdateFolderService(
                tx = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
                userRepository = get(),
            )
        }

        single {
            DeleteFolderService(
                tx = get(),
                folderRepository = get(),
                linkRepository = get(),
                userRepository = get(),
                folderMemberRepository = get(),
                todoRepository = get(),
                notificationRepository = get(),
                taskScheduler = get(),
            )
        }

        single {
            TransferFolderOwnerService(
                tx = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
                userRepository = get(),
            )
        }

        single {
            DeleteFolderMemberService(
                tx = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
                userRepository = get(),
            )
        }

        single {
            GetFolderMembersService(
                tx = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
                userRepository = get(),
            )
        }

        single {
            CreateFolderInvitationService(
                tx = get(),
                folderRepository = get(),
                userRepository = get(),
                securityConfig = get(),
            )
        }

        single {
            AcceptFolderInvitationService(
                tx = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
                userRepository = get(),
                securityConfig = get(),
            )
        }

        single {
            CreateLinkService(
                tx = get(),
                linkRepository = get(),
                todoRepository = get(),
                userRepository = get(),
                folderRepository = get(),
                folderAccessValidator = get(),
                scheduleTodoNotificationService = get(),
                urlResolver = get(),
                linkContentRepository = get(),
                linkContentSignal = get(),
                linkPreviewFillSignal = get(),
            )
        }

        single {
            GetLinkDetailService(
                tx = get(),
                linkRepository = get(),
                todoRepository = get(),
            )
        }

        single {
            GetLinkVersionService(
                tx = get(),
                linkRepository = get(),
                userRepository = get(),
            )
        }

        single {
            GetLinksService(
                tx = get(),
                linkRepository = get(),
                todoRepository = get(),
                userRepository = get(),
                folderAccessValidator = get(),
            )
        }

        single {
            SetLinkPrivacyService(
                tx = get(),
                linkRepository = get(),
                userRepository = get(),
                folderRepository = get(),
            )
        }

        single {
            UpdateLinkService(
                tx = get(),
                linkRepository = get(),
                userRepository = get(),
                folderRepository = get(),
                folderAccessValidator = get(),
                urlResolver = get(),
                linkContentRepository = get(),
                linkContentSignal = get(),
            )
        }

        single {
            PatchLinkService(
                tx = get(),
                linkRepository = get(),
                todoRepository = get(),
                userRepository = get(),
                folderRepository = get(),
                folderAccessValidator = get(),
                scheduleTodoNotificationService = get(),
                urlResolver = get(),
            )
        }

        single {
            DeleteLinkService(
                tx = get(),
                linkRepository = get(),
                userRepository = get(),
            )
        }

        single {
            SetLinkFavoriteService(
                tx = get(),
                linkRepository = get(),
                userRepository = get(),
            )
        }

        single {
            RecordLinkViewService(
                tx = get(),
                linkRepository = get(),
                linkViewRepository = get(),
                userRepository = get(),
            )
        }

        single {
            SetLinkForgottenExclusionService(
                tx = get(),
                linkRepository = get(),
                userRepository = get(),
            )
        }

        single {
            CopyLinkService(
                tx = get(),
                userRepository = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
                linkRepository = get(),
                linkContentRepository = get(),
                linkContentSignal = get(),
            )
        }

        single {
            GetNotificationsService(
                tx = get(),
                notificationRepository = get(),
                userRepository = get(),
            )
        }

        single {
            SendAnnouncementService(
                tx = get(),
                userRepository = get(),
                notificationRepository = get(),
                deviceTokenRepository = get(),
                senderRouter = get(),
                log = LoggerFactory.getLogger(SendAnnouncementService::class.java),
            )
        }

        single {
            CreatePostService(
                tx = get(),
                postRepository = get(),
                userRepository = get(),
                sendAnnouncementService = get(),
                log = LoggerFactory.getLogger(CreatePostService::class.java),
            )
        }

        single {
            GetPostService(
                tx = get(),
                postRepository = get(),
                userRepository = get(),
            )
        }

        single {
            GetPostsService(
                tx = get(),
                postRepository = get(),
                userRepository = get(),
            )
        }

        single {
            UpdatePostService(
                tx = get(),
                userRepository = get(),
                postRepository = get(),
            )
        }

        single {
            DeletePostService(
                tx = get(),
                userRepository = get(),
                postRepository = get(),
                notificationRepository = get(),
            )
        }

        single {
            GetUnreadNotificationCountService(
                tx = get(),
                notificationRepository = get(),
                userRepository = get(),
            )
        }

        single {
            ReadNotificationService(
                tx = get(),
                notificationRepository = get(),
                userRepository = get(),
            )
        }

        single {
            UpdateLinkAiSummaryService(
                tx = get(),
                userRepository = get(),
                folderRepository = get(),
                folderAccessValidator = get(),
                linkRepository = get(),
                userProviderRepository = get(),
                availableModelRepository = get(),
                aiJobRepository = get(),
                promptSpecRepository = get(),
                promptVariableRepository = get(),
                promptSpecOutputFieldRepository = get(),
                dispatcher = get(),
                aiProviderRepository = get(),
                urlResolver = get(),
                linkContentRepository = get(),
                linkContentSignal = get(),
                linkPreviewFillSignal = get(),
                todoRepository = get(),
                scheduleTodoNotificationService = get(),
            )
        }

        single {
            GetTodosService(
                tx = get(),
                todoRepository = get(),
                userRepository = get(),
            )
        }

        single {
            GetTodoCountsService(
                tx = get(),
                todoRepository = get(),
                userRepository = get(),
            )
        }

        single {
            CreateTodoService(
                tx = get(),
                todoRepository = get(),
                linkRepository = get(),
                userRepository = get(),
                scheduleTodoNotificationService = get(),
            )
        }

        single {
            UpdateTodoService(
                tx = get(),
                todoRepository = get(),
                linkRepository = get(),
                userRepository = get(),
                scheduleTodoNotificationService = get(),
            )
        }

        single {
            PatchTodoService(
                tx = get(),
                todoRepository = get(),
                userRepository = get(),
                scheduleTodoNotificationService = get(),
            )
        }

        single {
            GetLinkTodosService(
                tx = get(),
                todoRepository = get(),
                linkRepository = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
                userRepository = get(),
            )
        }

        single {
            PatchLinkTodosService(
                tx = get(),
                todoRepository = get(),
                linkRepository = get(),
                userRepository = get(),
                scheduleTodoNotificationService = get(),
            )
        }

        single {
            CompleteTodoService(
                tx = get(),
                todoRepository = get(),
                userRepository = get(),
                scheduleTodoNotificationService = get(),
            )
        }

        single {
            DeleteTodoService(
                tx = get(),
                todoRepository = get(),
                userRepository = get(),
                scheduleTodoNotificationService = get(),
            )
        }

        single {
            ScheduleTodoNotificationService(
                tx = get(),
                notificationRepository = get(),
                linkRepository = get(),
                taskScheduler = get(),
            )
        }

        single {
            UploadImageService(
                tx = get(),
                userRepository = get(),
                imageStorage = get(),
                previewClient = get(),
                urlResolver = get(),
            )
        }

        single {
            CreateImportPreviewService(
                tx = get(),
                userRepository = get(),
                folderRepository = get(),
                linkRepository = get(),
            )
        }

        single {
            CreateImportService(
                tx = get(),
                userRepository = get(),
                folderRepository = get(),
                linkRepository = get(),
                bookmarkImportRepository = get(),
                importThumbnailSignal = get(),
                linkContentRepository = get(),
                linkContentSignal = get(),
            )
        }

        single {
            GetImportsService(
                tx = get(),
                userRepository = get(),
                bookmarkImportRepository = get(),
            )
        }

        single {
            GetImportDetailService(
                tx = get(),
                userRepository = get(),
                folderRepository = get(),
                bookmarkImportRepository = get(),
            )
        }

        single {
            GetImportReversalPreviewService(
                tx = get(),
                userRepository = get(),
                folderRepository = get(),
                linkRepository = get(),
                bookmarkImportRepository = get(),
            )
        }

        single {
            CreateImportReversalService(
                tx = get(),
                userRepository = get(),
                folderRepository = get(),
                linkRepository = get(),
                bookmarkImportRepository = get(),
            )
        }
    }
