package com.arcalinki.ai.repository.table

import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.domain.AiJobFailure
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toKotlinInstant

object AiJobFailures : Table("ai_job_failures") {
    val id = long("id").autoIncrement()
    val aiJobId = reference("ai_job_id", AiJobs.id, onDelete = ReferenceOption.CASCADE)
    val modelId = reference("model_id", AvailableModels.id, onDelete = ReferenceOption.RESTRICT)
    val round = integer("round")
    val reasonDetail = enumerationByName<AiFailureDetail>("reason_detail", 40)
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)

    init {
        index("ai_job_failures_ai_job_id_idx", false, aiJobId)
        index("ai_job_failures_model_id_idx", false, modelId)
    }
}

fun ResultRow.toAiJobFailureDomain(): AiJobFailure =
    AiJobFailure(
        id = this[AiJobFailures.id],
        aiJobId = this[AiJobFailures.aiJobId],
        modelId = this[AiJobFailures.modelId],
        round = this[AiJobFailures.round],
        reasonDetail = this[AiJobFailures.reasonDetail],
        createdAt = this[AiJobFailures.createdAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromDomain(failure: AiJobFailure) {
    this[AiJobFailures.aiJobId] = failure.aiJobId
    this[AiJobFailures.modelId] = failure.modelId
    this[AiJobFailures.round] = failure.round
    this[AiJobFailures.reasonDetail] = failure.reasonDetail
}
