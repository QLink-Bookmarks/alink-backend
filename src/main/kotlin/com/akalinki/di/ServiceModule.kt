package com.akalinki.di

import com.akalinki.action.service.CompleteActionService
import com.akalinki.action.service.CreateActionService
import com.akalinki.action.service.DeleteActionService
import com.akalinki.action.service.GetActionCountsService
import com.akalinki.action.service.GetActionsService
import com.akalinki.action.service.GetLinkActionsService
import com.akalinki.action.service.PatchActionService
import com.akalinki.action.service.PatchLinkActionsService
import com.akalinki.action.service.UpdateActionService
import com.akalinki.ai.service.AiAdminValidator
import com.akalinki.ai.service.CreateAiProviderService
import com.akalinki.ai.service.CreateAvailableModelService
import com.akalinki.ai.service.GetAiDailyUsagesService
import com.akalinki.ai.service.GetAiProviderModelsService
import com.akalinki.ai.service.GetAiProviderService
import com.akalinki.ai.service.GetAiProvidersService
import com.akalinki.ai.service.GetAiSharedKeyService
import com.akalinki.ai.service.GetCommonPromptVariablesService
import com.akalinki.ai.service.GetPromptSpecsService
import com.akalinki.ai.service.PutAiSharedKeyService
import com.akalinki.ai.service.PutAiUserProviderService
import com.akalinki.ai.service.UpdateAiProviderActiveService
import com.akalinki.ai.service.UpdateAiProviderService
import com.akalinki.ai.service.UpdateAvailableModelActiveService
import com.akalinki.ai.service.UpdateAvailableModelService
import com.akalinki.ai.service.UpdateCommonPromptVariablesService
import com.akalinki.ai.service.UpdateLinkAiSummaryService
import com.akalinki.ai.service.UpdatePromptSpecService
import com.akalinki.auth.service.AuthTokenService
import com.akalinki.auth.service.ConnectAuthProviderService
import com.akalinki.auth.service.RandomUserNameGenerator
import com.akalinki.auth.service.RefreshAuthTokenService
import com.akalinki.auth.service.RefreshNativeAuthTokenService
import com.akalinki.auth.service.RefreshWebAuthTokenService
import com.akalinki.auth.service.SignInAdminService
import com.akalinki.auth.service.SignInService
import com.akalinki.auth.service.SignOutService
import com.akalinki.bookmarkimport.service.CreateImportPreviewService
import com.akalinki.bookmarkimport.service.CreateImportReversalService
import com.akalinki.bookmarkimport.service.CreateImportService
import com.akalinki.bookmarkimport.service.GetImportDetailService
import com.akalinki.bookmarkimport.service.GetImportReversalPreviewService
import com.akalinki.bookmarkimport.service.GetImportsService
import com.akalinki.device.service.DeleteDeviceService
import com.akalinki.device.service.PutDeviceService
import com.akalinki.folder.service.AcceptFolderInvitationService
import com.akalinki.folder.service.CreateFolderInvitationService
import com.akalinki.folder.service.CreateFolderService
import com.akalinki.folder.service.DeleteFolderMemberService
import com.akalinki.folder.service.DeleteFolderService
import com.akalinki.folder.service.FolderAccessValidator
import com.akalinki.folder.service.GetFolderMembersService
import com.akalinki.folder.service.GetFolderService
import com.akalinki.folder.service.GetFoldersService
import com.akalinki.folder.service.SetFolderPrivacyService
import com.akalinki.folder.service.TransferFolderOwnerService
import com.akalinki.folder.service.UpdateFolderService
import com.akalinki.image.service.UploadImageService
import com.akalinki.link.service.CopyLinkService
import com.akalinki.link.service.CreateLinkPreviewService
import com.akalinki.link.service.CreateLinkService
import com.akalinki.link.service.DeleteLinkService
import com.akalinki.link.service.GetLinkDetailService
import com.akalinki.link.service.GetLinkVersionService
import com.akalinki.link.service.GetLinksService
import com.akalinki.link.service.PatchLinkService
import com.akalinki.link.service.RecordLinkViewService
import com.akalinki.link.service.SetLinkFavoriteService
import com.akalinki.link.service.SetLinkForgottenExclusionService
import com.akalinki.link.service.SetLinkPrivacyService
import com.akalinki.link.service.UpdateLinkService
import com.akalinki.notification.service.GetNotificationsService
import com.akalinki.notification.service.GetUnreadNotificationCountService
import com.akalinki.notification.service.ReadNotificationService
import com.akalinki.notification.service.ScheduleActionNotificationService
import com.akalinki.notification.service.SendAnnouncementService
import com.akalinki.post.service.CreatePostService
import com.akalinki.post.service.DeletePostService
import com.akalinki.post.service.GetPostService
import com.akalinki.post.service.GetPostsService
import com.akalinki.post.service.UpdatePostService
import com.akalinki.user.service.DeleteAccountService
import com.akalinki.user.service.GetMyHomeService
import com.akalinki.user.service.GetMyProfileService
import com.akalinki.user.service.GetMySettingsService
import com.akalinki.user.service.UpdateMyAgreementsService
import com.akalinki.user.service.UpdateMyProfileService
import com.akalinki.user.service.UpdateMySettingsService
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
