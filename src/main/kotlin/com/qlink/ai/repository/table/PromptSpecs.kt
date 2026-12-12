package com.qlink.ai.repository.table

import com.qlink.ai.domain.PromptSpecType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.Instant
import kotlin.time.toJavaInstant

object PromptSpecs : Table("prompt_specs") {
    val id = long("id").autoIncrement()
    val providerId = long("provider_id").nullable()
    val type = enumerationByName<PromptSpecType>("type", 10)
    val content = text("content")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)
}

fun UpdateBuilder<*>.fromPromptSpec(
    providerId: Long,
    type: PromptSpecType,
    content: String,
    updatedAt: Instant,
) {
    this[PromptSpecs.providerId] = providerId
    this[PromptSpecs.type] = type
    this[PromptSpecs.content] = content
    this[PromptSpecs.updatedAt] = updatedAt.toJavaInstant()
}
