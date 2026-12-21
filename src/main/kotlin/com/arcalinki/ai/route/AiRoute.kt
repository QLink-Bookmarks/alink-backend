package com.arcalinki.ai.route

import com.arcalinki.ai.dto.CreateAiProviderRequest
import com.arcalinki.ai.dto.CreateAvailableModelRequest
import com.arcalinki.ai.dto.PutAiSharedKeyRequest
import com.arcalinki.ai.dto.PutAiUserProviderRequest
import com.arcalinki.ai.dto.UpdateAiActiveRequest
import com.arcalinki.ai.dto.UpdateAiProviderRequest
import com.arcalinki.ai.dto.UpdateAvailableModelRequest
import com.arcalinki.ai.dto.UpdateCommonPromptVariablesRequest
import com.arcalinki.ai.dto.UpdatePromptSpecRequest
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
import com.arcalinki.ai.service.UpdatePromptSpecService
import com.arcalinki.auth.domain.JwtPrincipal
import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.response.respondSuccess
import io.github.smiley4.ktoropenapi.resources.get
import io.github.smiley4.ktoropenapi.resources.post
import io.github.smiley4.ktoropenapi.resources.put
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.receive
import io.ktor.server.routing.Route
import org.koin.ktor.ext.inject

fun Route.aiRoutes() {
    val getAiProvidersService by inject<GetAiProvidersService>()
    val getAiProviderModelsService by inject<GetAiProviderModelsService>()
    val putAiUserProviderService by inject<PutAiUserProviderService>()
    val getAiProviderService by inject<GetAiProviderService>()
    val getAiSharedKeyService by inject<GetAiSharedKeyService>()
    val putAiSharedKeyService by inject<PutAiSharedKeyService>()
    val getAiDailyUsagesService by inject<GetAiDailyUsagesService>()
    val getPromptSpecsService by inject<GetPromptSpecsService>()
    val getCommonPromptVariablesService by inject<GetCommonPromptVariablesService>()
    val updatePromptSpecService by inject<UpdatePromptSpecService>()
    val updateCommonPromptVariablesService by inject<UpdateCommonPromptVariablesService>()
    val createAiProviderService by inject<CreateAiProviderService>()
    val updateAiProviderService by inject<UpdateAiProviderService>()
    val updateAiProviderActiveService by inject<UpdateAiProviderActiveService>()
    val createAvailableModelService by inject<CreateAvailableModelService>()
    val updateAvailableModelService by inject<UpdateAvailableModelService>()
    val updateAvailableModelActiveService by inject<UpdateAvailableModelActiveService>()

    authenticate(optional = true) {
        get<AiResources.Providers>(getAiProvidersDocs()) { resource ->
            val response =
                getAiProvidersService.getAiProviders(
                    loginId =
                        call
                            .principal<JwtPrincipal>()
                            ?.userId,
                    includesInactive = resource.includesInactive,
                )

            call.respondSuccess(HttpStatusCode.OK, response)
        }
    }

    authenticate(optional = true) {
        get<AiResources.Providers.Models>(getAiProviderModelsDocs()) { resource ->
            val principal = call.principal<JwtPrincipal>()
            val response =
                getAiProviderModelsService.getAiProviderModels(
                    loginId = principal?.userId,
                    isMine = resource.isMine,
                )

            call.respondSuccess(HttpStatusCode.OK, response)
        }
    }

    authenticate {
        put<AiResources.UserProviders>(putAiUserProviderDocs()) {
            val principal = call.principal<JwtPrincipal>()!!
            val request = call.receive<PutAiUserProviderRequest>()
            val response = putAiUserProviderService.putAiUserProvider(principal.userId, request)

            call.respondSuccess(HttpStatusCode.Created, response)
        }
    }

    authenticate {
        get<AiResources.Providers.ById>(getAiProviderDocs()) { resource ->
            val response =
                getAiProviderService.getAiProvider(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    id = resource.id,
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        get<AiResources.Providers.ById.SharedKey>(getAiSharedKeyDocs()) { resource ->
            val response =
                getAiSharedKeyService.getAiSharedKey(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    providerId = resource.parent.id,
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        put<AiResources.Providers.ById.SharedKey>(putAiSharedKeyDocs()) { resource ->
            val request =
                try {
                    call.receive<PutAiSharedKeyRequest>()
                } catch (_: BadRequestException) {
                    throw BusinessException(ErrorCode.COMMON_BAD_REQUEST)
                }
            val response =
                putAiSharedKeyService.putAiSharedKey(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    providerId = resource.parent.id,
                    request = request,
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        get<AiResources.DailyUsages>(getAiDailyUsagesDocs()) { resource ->
            val response =
                getAiDailyUsagesService.getAiDailyUsages(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    startDate = resource.startDate,
                    endDate = resource.endDate,
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        get<AiResources.Specs>(getPromptSpecsDocs()) {
            val response =
                getPromptSpecsService.getPromptSpecs(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        put<AiResources.Specs.ByProviderId>(updatePromptSpecDocs()) { resource ->
            val response =
                updatePromptSpecService.updatePromptSpec(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    providerId = resource.providerId,
                    request = call.receive<UpdatePromptSpecRequest>(),
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        get<AiResources.Specs.CommonVariables>(getCommonPromptVariablesDocs()) {
            val response =
                getCommonPromptVariablesService.getCommonPromptVariables(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        put<AiResources.Specs.CommonVariables>(updateCommonPromptVariablesDocs()) {
            val response =
                updateCommonPromptVariablesService.updateCommonPromptVariables(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    request = call.receive<UpdateCommonPromptVariablesRequest>(),
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        post<AiResources.Providers>(createAiProviderDocs()) {
            val response =
                createAiProviderService.createAiProvider(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    request = call.receive<CreateAiProviderRequest>(),
                )
            call.respondSuccess(HttpStatusCode.Created, response)
        }
        put<AiResources.Providers.ById>(updateAiProviderDocs()) { resource ->
            val response =
                updateAiProviderService.updateAiProvider(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    id = resource.id,
                    request = call.receive<UpdateAiProviderRequest>(),
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        put<AiResources.Providers.ById.Active>(updateAiProviderActiveDocs()) { resource ->
            val response =
                updateAiProviderActiveService.updateAiProviderActive(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    id = resource.parent.id,
                    request = call.receive<UpdateAiActiveRequest>(),
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        post<AiResources.Models>(createAvailableModelDocs()) {
            val response =
                createAvailableModelService.createAvailableModel(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    request = call.receive<CreateAvailableModelRequest>(),
                )
            call.respondSuccess(HttpStatusCode.Created, response)
        }
        put<AiResources.Models.ById>(updateAvailableModelDocs()) { resource ->
            val response =
                updateAvailableModelService.updateAvailableModel(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    id = resource.id,
                    request = call.receive<UpdateAvailableModelRequest>(),
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
        put<AiResources.Models.ById.Active>(updateAvailableModelActiveDocs()) { resource ->
            val response =
                updateAvailableModelActiveService.updateAvailableModelActive(
                    loginId =
                        call
                            .principal<JwtPrincipal>()!!
                            .userId,
                    id = resource.parent.id,
                    request = call.receive<UpdateAiActiveRequest>(),
                )
            call.respondSuccess(HttpStatusCode.OK, response)
        }
    }
}
