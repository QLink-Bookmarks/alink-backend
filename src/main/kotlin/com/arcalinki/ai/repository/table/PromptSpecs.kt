package com.arcalinki.ai.repository.table

import com.arcalinki.ai.domain.PromptSpec
import com.arcalinki.ai.domain.PromptSpecType
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object PromptSpecs : Table("prompt_specs") {
    val id = long("id").autoIncrement()
    val providerId = reference("provider_id", AiProviders.id, onDelete = ReferenceOption.CASCADE).nullable()
    val type = enumerationByName<PromptSpecType>("type", 10)
    val content = text("content")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)
}

fun ResultRow.toPromptSpecDomain(): PromptSpec =
    PromptSpec(
        id = this[PromptSpecs.id],
        providerId = this[PromptSpecs.providerId],
        type = this[PromptSpecs.type],
        content = this[PromptSpecs.content],
        createdAt = this[PromptSpecs.createdAt].toKotlinInstant(),
        updatedAt = this[PromptSpecs.updatedAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromDomain(value: PromptSpec) {
    this[PromptSpecs.providerId] = value.providerId
    this[PromptSpecs.type] = value.type
    this[PromptSpecs.content] = value.content
    value.updatedAt
        ?.let { this[PromptSpecs.updatedAt] = it.toJavaInstant() }
}
