package com.arcalinki.di

import com.arcalinki.action.service.CompleteActionService
import com.arcalinki.action.service.CreateActionService
import com.arcalinki.action.service.DeleteActionService
import com.arcalinki.action.service.GetActionCountsService
import com.arcalinki.action.service.GetActionsService
import com.arcalinki.action.service.GetLinkActionsService
import com.arcalinki.action.service.PatchActionService
import com.arcalinki.action.service.PatchLinkActionsService
import com.arcalinki.action.service.UpdateActionService
import com.arcalinki.ai.service.AiAdminValidator
import com.arcalinki.ai.service.CreateAiProviderService
import com.arcalinki.ai.service.CreateAvailableModelService
import com.arcalinki.ai.service.GetAiDailyUsagesService
import com.arcalinki.ai.service.GetAiProviderModelsService
import com.arcalinki.ai.service.GetAiProviderService
import com.arcalinki.ai.service.GetAiProvidersService
import com.arcalinki.ai.service.GetAiSharedKeyService
import com.arcalinki.ai.service.GetCommonPromptVariablesService
import com.arcalinki.ai.service.GetPromptSpecsService
import com.arcalinki.ai.service.PutAiSharedKeyService
import com.arcalinki.ai.service.PutAiUserProviderService
import com.arcalinki.ai.service.UpdateAiProviderActiveService
import com.arcalinki.ai.service.UpdateAiProviderService
import com.arcalinki.ai.service.UpdateAvailableModelActiveService
import com.arcalinki.ai.service.UpdateAvailableModelService
import com.arcalinki.ai.service.UpdateCommonPromptVariablesService
import com.arcalinki.ai.service.UpdateLinkAiSummaryService
import com.arcalinki.ai.service.UpdatePromptSpecService
import com.arcalinki.appversion.service.AppVersionAdminValidator
import com.arcalinki.appversion.service.GetAppVersionService
import com.arcalinki.appversion.service.GetAppVersionsService
import com.arcalinki.appversion.service.PutAppVersionService
import com.arcalinki.auth.service.AuthTokenService
import com.arcalinki.auth.service.ConnectAuthProviderService
import com.arcalinki.auth.service.RandomUserNameGenerator
import com.arcalinki.auth.service.RefreshAuthTokenService
import com.arcalinki.auth.service.RefreshNativeAuthTokenService
import com.arcalinki.auth.service.RefreshWebAuthTokenService
import com.arcalinki.auth.service.SignInAdminService
import com.arcalinki.auth.service.SignInService
import com.arcalinki.auth.service.SignOutService
import com.arcalinki.bookmarkimport.service.CreateImportPreviewService
import com.arcalinki.bookmarkimport.service.CreateImportReversalService
import com.arcalinki.bookmarkimport.service.CreateImportService
import com.arcalinki.bookmarkimport.service.GetImportDetailService
import com.arcalinki.bookmarkimport.service.GetImportReversalPreviewService
import com.arcalinki.bookmarkimport.service.GetImportsService
import com.arcalinki.device.service.DeleteDeviceService
import com.arcalinki.device.service.PutDeviceService
import com.arcalinki.folder.service.AcceptFolderInvitationService
import com.arcalinki.folder.service.CreateFolderInvitationService
import com.arcalinki.folder.service.CreateFolderService
import com.arcalinki.folder.service.DeleteFolderMemberService
import com.arcalinki.folder.service.DeleteFolderService
import com.arcalinki.folder.service.FolderAccessValidator
import com.arcalinki.folder.service.GetFolderMembersService
import com.arcalinki.folder.service.GetFolderService
import com.arcalinki.folder.service.GetFoldersService
import com.arcalinki.folder.service.SetFolderPrivacyService
import com.arcalinki.folder.service.TransferFolderOwnerService
import com.arcalinki.folder.service.UpdateFolderService
import com.arcalinki.image.service.UploadImageService
import com.arcalinki.link.service.CopyLinkService
import com.arcalinki.link.service.CreateLinkPreviewService
import com.arcalinki.link.service.CreateLinkService
import com.arcalinki.link.service.DeleteLinkService
import com.arcalinki.link.service.GetLinkDetailService
import com.arcalinki.link.service.GetLinkVersionService
import com.arcalinki.link.service.GetLinksService
import com.arcalinki.link.service.PatchLinkService
import com.arcalinki.link.service.RecordLinkViewService
import com.arcalinki.link.service.SetLinkFavoriteService
import com.arcalinki.link.service.SetLinkForgottenExclusionService
import com.arcalinki.link.service.SetLinkPrivacyService
import com.arcalinki.link.service.UpdateLinkService
import com.arcalinki.notification.service.GetNotificationsService
import com.arcalinki.notification.service.GetUnreadNotificationCountService
import com.arcalinki.notification.service.ReadNotificationService
import com.arcalinki.notification.service.ScheduleActionNotificationService
import com.arcalinki.notification.service.SendAnnouncementService
import com.arcalinki.post.service.CreatePostService
import com.arcalinki.post.service.DeletePostService
import com.arcalinki.post.service.GetPostService
import com.arcalinki.post.service.GetPostsService
import com.arcalinki.post.service.UpdatePostService
import com.arcalinki.user.service.DeleteAccountService
import com.arcalinki.user.service.GetMyHomeService
import com.arcalinki.user.service.GetMyProfileService
import com.arcalinki.user.service.GetMySettingsService
import com.arcalinki.user.service.UpdateMyAgreementsService
import com.arcalinki.user.service.UpdateMyProfileService
import com.arcalinki.user.service.UpdateMySettingsService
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
            GetAppVersionService(tx = get(), appVersionRepository = get())
        }

        single {
            AppVersionAdminValidator(userRepository = get())
        }

        single {
            GetAppVersionsService(tx = get(), adminValidator = get(), appVersionRepository = get())
        }

        single {
            PutAppVersionService(tx = get(), adminValidator = get(), appVersionRepository = get())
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
                actionRepository = get(),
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
                actionRepository = get(),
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
                actionRepository = get(),
                userRepository = get(),
                folderRepository = get(),
                folderAccessValidator = get(),
                scheduleActionNotificationService = get(),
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
                actionRepository = get(),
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
                actionRepository = get(),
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
                actionRepository = get(),
                userRepository = get(),
                folderRepository = get(),
                folderAccessValidator = get(),
                scheduleActionNotificationService = get(),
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
                actionRepository = get(),
                scheduleActionNotificationService = get(),
            )
        }

        single {
            GetActionsService(
                tx = get(),
                actionRepository = get(),
                userRepository = get(),
            )
        }

        single {
            GetActionCountsService(
                tx = get(),
                actionRepository = get(),
                userRepository = get(),
            )
        }

        single {
            CreateActionService(
                tx = get(),
                actionRepository = get(),
                linkRepository = get(),
                userRepository = get(),
                scheduleActionNotificationService = get(),
            )
        }

        single {
            UpdateActionService(
                tx = get(),
                actionRepository = get(),
                linkRepository = get(),
                userRepository = get(),
                scheduleActionNotificationService = get(),
            )
        }

        single {
            PatchActionService(
                tx = get(),
                actionRepository = get(),
                userRepository = get(),
                scheduleActionNotificationService = get(),
            )
        }

        single {
            GetLinkActionsService(
                tx = get(),
                actionRepository = get(),
                linkRepository = get(),
                folderRepository = get(),
                folderMemberRepository = get(),
                userRepository = get(),
            )
        }

        single {
            PatchLinkActionsService(
                tx = get(),
                actionRepository = get(),
                linkRepository = get(),
                userRepository = get(),
                scheduleActionNotificationService = get(),
            )
        }

        single {
            CompleteActionService(
                tx = get(),
                actionRepository = get(),
                userRepository = get(),
                scheduleActionNotificationService = get(),
            )
        }

        single {
            DeleteActionService(
                tx = get(),
                actionRepository = get(),
                userRepository = get(),
                scheduleActionNotificationService = get(),
            )
        }

        single {
            ScheduleActionNotificationService(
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
