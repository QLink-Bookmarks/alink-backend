package com.arcalinki.ai.repository.table

import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.domain.AiFailureReason
import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.domain.AiJobStatus
import com.arcalinki.folder.repository.table.Folders
import com.arcalinki.link.repository.table.Links
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Clock
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object AiJobs : Table("ai_jobs") {
    val id = long("id").autoIncrement()
    val linkId = reference("link_id", Links.id, onDelete = ReferenceOption.CASCADE)
    val userProviderId = reference("user_provider_id", UserProviders.id, onDelete = ReferenceOption.RESTRICT)
    val requestModelId = reference("request_model_id", AvailableModels.id, onDelete = ReferenceOption.RESTRICT)
    val responseModelId =
        reference(
            "response_model_id",
            AvailableModels.id,
            onDelete = ReferenceOption.SET_NULL,
        ).nullable()
    val requestedUrl = text("requested_url")
    val hasRequestedTitle = bool("has_requested_title").default(false)
    val prompt = text("prompt")
    val fixedFolderId = reference("fixed_folder_id", Folders.id, onDelete = ReferenceOption.SET_NULL).nullable()
    val systemPrompt = text("system_prompt").nullable()
    val outputSchema = text("output_schema").nullable()
    val response = text("response").nullable()
    val status = enumerationByName<AiJobStatus>("status", 1).default(AiJobStatus.P)
    val reason = enumerationByName<AiFailureReason>("reason", 30).nullable()
    val reasonDetail = enumerationByName<AiFailureDetail>("reason_detail", 40).nullable()
    val requestedAt = timestamp("requested_at").defaultExpression(CurrentTimestamp)
    val startedAt = timestamp("started_at").nullable()
    val completedAt = timestamp("completed_at").nullable()
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        index("ai_jobs_link_id_idx", false, linkId)
        index("ai_jobs_user_provider_id_idx", false, userProviderId)
        index("ai_jobs_request_model_id_idx", false, requestModelId)
        index("ai_jobs_response_model_id_idx", false, responseModelId)
        index("ai_jobs_status_idx", false, status)
    }
}

fun ResultRow.toAiJobDomain(): AiJob =
    AiJob(
        id = this[AiJobs.id],
        linkId = this[AiJobs.linkId],
        userProviderId = this[AiJobs.userProviderId],
        requestModelId = this[AiJobs.requestModelId],
        responseModelId = this[AiJobs.responseModelId],
        requestedUrl = this[AiJobs.requestedUrl],
        prompt = this[AiJobs.prompt],
        fixedFolderId = this[AiJobs.fixedFolderId],
        systemPrompt = this[AiJobs.systemPrompt],
        outputSchema = this[AiJobs.outputSchema],
        response = this[AiJobs.response],
        status = this[AiJobs.status],
        requestedAt = this[AiJobs.requestedAt].toKotlinInstant(),
        startedAt = this[AiJobs.startedAt]?.toKotlinInstant(),
        completedAt = this[AiJobs.completedAt]?.toKotlinInstant(),
        createdAt = this[AiJobs.createdAt].toKotlinInstant(),
        updatedAt = this[AiJobs.updatedAt].toKotlinInstant(),
        reasonDetail = this[AiJobs.reasonDetail],
        hasRequestedTitle = this[AiJobs.hasRequestedTitle],
    )

fun UpdateBuilder<*>.fromNewDomain(aiJob: AiJob) {
    fromDomain(aiJob)
    this[AiJobs.hasRequestedTitle] = aiJob.hasRequestedTitle
    this[AiJobs.fixedFolderId] = aiJob.fixedFolderId
    this[AiJobs.systemPrompt] = aiJob.systemPrompt
    this[AiJobs.outputSchema] = aiJob.outputSchema
}

fun UpdateBuilder<*>.fromDomain(aiJob: AiJob) {
    this[AiJobs.linkId] = aiJob.linkId
    this[AiJobs.userProviderId] = aiJob.userProviderId
    this[AiJobs.requestModelId] = aiJob.requestModelId
    this[AiJobs.responseModelId] = aiJob.responseModelId
    this[AiJobs.requestedUrl] = aiJob.requestedUrl
    this[AiJobs.prompt] = aiJob.prompt
    this[AiJobs.response] = aiJob.response
    this[AiJobs.status] = aiJob.status
    this[AiJobs.reason] = aiJob.reason
    this[AiJobs.reasonDetail] = aiJob.reasonDetail
    aiJob.requestedAt
        ?.let { this[AiJobs.requestedAt] = it.toJavaInstant() }
    this[AiJobs.startedAt] =
        aiJob.startedAt
            ?.toJavaInstant()
    this[AiJobs.completedAt] =
        aiJob.completedAt
            ?.toJavaInstant()
}

fun UpdateBuilder<*>.refreshAiJobUpdatedAt() {
    this[AiJobs.updatedAt] =
        Clock.System
            .now()
            .toJavaInstant()
}
