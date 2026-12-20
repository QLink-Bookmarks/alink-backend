package com.arcalinki.ai.repository.table

import com.arcalinki.ai.domain.PromptVariable
import org.jetbrains.exposed.v1.core.ReferenceOption
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.javatime.timestamp
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant

object PromptVariables : Table("prompt_variables") {
    val id = long("id").autoIncrement()
    val providerId = reference("provider_id", AiProviders.id, onDelete = ReferenceOption.CASCADE).nullable()
    val name = varchar("name", 50)
    val value = text("value")
    val createdAt = timestamp("created_at").defaultExpression(CurrentTimestamp)
    val updatedAt = timestamp("updated_at").defaultExpression(CurrentTimestamp)

    override val primaryKey = PrimaryKey(id)
}

fun PromptVariables.selectLatestVariables() =
    selectAll()
        .withDistinctOn(providerId to SortOrder.ASC, name to SortOrder.ASC)
        .orderBy(id to SortOrder.DESC)

fun ResultRow.toPromptVariableDomain(): PromptVariable =
    PromptVariable(
        id = this[PromptVariables.id],
        providerId = this[PromptVariables.providerId],
        name = this[PromptVariables.name],
        value = this[PromptVariables.value],
        createdAt = this[PromptVariables.createdAt].toKotlinInstant(),
        updatedAt = this[PromptVariables.updatedAt].toKotlinInstant(),
    )

fun UpdateBuilder<*>.fromDomain(value: PromptVariable) {
    this[PromptVariables.providerId] = value.providerId
    this[PromptVariables.name] = value.name
    this[PromptVariables.value] = value.value
    value.updatedAt
        ?.let { this[PromptVariables.updatedAt] = it.toJavaInstant() }
}
