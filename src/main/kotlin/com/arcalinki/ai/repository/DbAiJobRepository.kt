package com.arcalinki.ai.repository

import com.arcalinki.ai.domain.AiJob
import com.arcalinki.ai.domain.AiJobStatus
import com.arcalinki.ai.repository.table.AiJobs
import com.arcalinki.ai.repository.table.fromDomain
import com.arcalinki.ai.repository.table.fromNewDomain
import com.arcalinki.ai.repository.table.refreshAiJobUpdatedAt
import com.arcalinki.ai.repository.table.toAiJobDomain
import com.arcalinki.common.database.DbNowMinus
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.javatime.CurrentTimestamp
import org.jetbrains.exposed.v1.jdbc.insertReturning
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.jdbc.updateReturning
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.time.toKotlinInstant

class DbAiJobRepository : AiJobRepository {
    override suspend fun insert(aiJob: AiJob): AiJob =
        AiJobs
            .insertReturning { it.fromNewDomain(aiJob) }
            .single()
            .toAiJobDomain()

    override suspend fun findById(aiJobId: Long): AiJob? =
        AiJobs
            .selectAll()
            .where { AiJobs.id eq aiJobId }
            .singleOrNull()
            ?.toAiJobDomain()

    override suspend fun findAllByLinkId(linkId: Long): List<AiJob> =
        AiJobs
            .selectAll()
            .where { AiJobs.linkId eq linkId }
            .orderBy(AiJobs.id to SortOrder.ASC)
            .map { it.toAiJobDomain() }

    override suspend fun findAllByStatus(status: AiJobStatus): List<AiJob> =
        AiJobs
            .selectAll()
            .where { AiJobs.status eq status }
            .orderBy(AiJobs.id to SortOrder.ASC)
            .map { it.toAiJobDomain() }

    override suspend fun update(aiJob: AiJob): AiJob =
        AiJobs
            .updateReturning(where = { AiJobs.id eq aiJob.id!! }) {
                it.fromDomain(aiJob)
                it.refreshAiJobUpdatedAt()
            }.single()
            .toAiJobDomain()

    override suspend fun markStarted(
        aiJobId: Long,
        staleAfter: Duration,
    ): Boolean =
        AiJobs.update(
            where = {
                (AiJobs.id eq aiJobId) and
                    (AiJobs.status eq AiJobStatus.P) and
                    AiJobs.startedAt
                        .isNull() and
                    (AiJobs.requestedAt greaterEq DbNowMinus(staleAfter))
            },
        ) {
            it[AiJobs.startedAt] = CurrentTimestamp
            it[AiJobs.updatedAt] = CurrentTimestamp
        } == 1

    override suspend fun countNotStarted(): Long =
        AiJobs
            .selectAll()
            .where {
                (AiJobs.status eq AiJobStatus.P) and
                    AiJobs.startedAt
                        .isNull()
            }.count()

    override suspend fun now(): Instant =
        TransactionManager.current().exec("SELECT LOCALTIMESTAMP") { result ->
            result.next()
            result
                .getTimestamp(1)
                .toInstant()
                .toKotlinInstant()
        }!!
}
