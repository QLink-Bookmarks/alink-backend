package com.arcalinki.ai.worker

import com.arcalinki.ai.domain.AiFailureDetail
import com.arcalinki.ai.dto.AiSummaryExecutionResult
import com.arcalinki.ai.worker.service.CompleteAiSummaryService
import com.arcalinki.ai.worker.service.CountPendingAiSummaryJobsService
import com.arcalinki.ai.worker.service.FailAiSummaryService
import com.arcalinki.ai.worker.service.ProcessAiSummaryService
import com.arcalinki.ai.worker.service.RecoverAiSummaryJobsService
import com.arcalinki.common.coroutines.catchingFailure
import com.arcalinki.common.logging.traceContext
import com.arcalinki.config.WorkerConfig
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.slf4j.Logger
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Clock
import kotlin.time.TimeSource

class AiSummaryWorker(
    private val processAiSummaryService: ProcessAiSummaryService,
    private val recoverAiSummaryJobsService: RecoverAiSummaryJobsService,
    private val countPendingAiSummaryJobsService: CountPendingAiSummaryJobsService,
    private val completeAiSummaryService: CompleteAiSummaryService,
    private val failAiSummaryService: FailAiSummaryService,
    private val channel: Channel<Long>,
    private val config: WorkerConfig,
    private val meterRegistry: MeterRegistry,
    private val traceIdLength: Int,
    private val log: Logger,
) {
    private val dispatcher =
        Dispatchers.IO
            .limitedParallelism(config.aiSummaryParallelism, DISPATCHER_NAME)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val inFlight = AtomicInteger(0).also { meterRegistry.gauge(IN_FLIGHT_METRIC, it) }
    private val pending = AtomicLong(0).also { meterRegistry.gauge(PENDING_METRIC, it) }

    fun start() {
        log.info("[WORKER] Starting AI summary worker")
        scope.launch(CoroutineName("$DISPATCHER_NAME-consumer")) {
            for (jobId in channel) {
                withContext(traceContext(traceIdLength)) {
                    val started =
                        TimeSource.Monotonic
                            .markNow()
                    log.info("[WORKER] Job has been detected: $jobId")
                    inFlight.incrementAndGet()
                    try {
                        catchingFailure { proceed(jobId) }
                            .onFailure { error ->
                                log.warn("[WORKER] Failed to process AI summary. jobId=$jobId", error)
                                catchingFailure { fail(jobId = jobId, reasonDetail = AiFailureDetail.UNCLASSIFIED) }
                                    .onFailure {
                                        log.warn(
                                            "[WORKER] Failed to mark AI summary failed. jobId=$jobId",
                                            it,
                                        )
                                    }
                            }
                    } finally {
                        inFlight.decrementAndGet()
                    }
                    catchingFailure { refreshPending() }
                    log.info(
                        "[WORKER] Job has been finished. jobId=$jobId, durationMs=${started.elapsedNow().inWholeMilliseconds}",
                    )
                }
            }
        }
        scope.launch(CoroutineName("$DISPATCHER_NAME-recovery")) {
            while (isActive) {
                withContext(traceContext(traceIdLength)) {
                    catchingFailure { recover() }
                        .onFailure { log.warn("[WORKER] Failed to recover AI summary jobs", it) }
                }
                delay(config.pollInterval)
            }
        }
    }

    fun stop() {
        log.info("[WORKER] Stopping AI summary worker")
        scope.cancel()
    }

    suspend fun recover() {
        val jobs = recoverAiSummaryJobsService.recover()
        jobs.expiredJobs.forEach { job ->
            failAiSummaryService.fail(
                jobId = job.id!!,
                reasonDetail = AiFailureDetail.JOB_EXPIRED,
                now =
                    Clock.System
                        .now(),
            )
            log.info("[WORKER] Stale job has been failed. jobId=${job.id}")
            countResult(RESULT_EXPIRED)
        }
        jobs.runnableJobs
            .forEach { job -> channel.send(job.id!!) }
        refreshPending()
    }

    suspend fun proceed(jobId: Long) {
        when (val result = processAiSummaryService.proceed(jobId)) {
            AiSummaryExecutionResult.Skipped -> {
                countResult(RESULT_SKIPPED)
            }

            AiSummaryExecutionResult.Aborted -> {
                failAiSummaryService.fail(
                    jobId = jobId,
                    reasonDetail = AiFailureDetail.JOB_CONTEXT_LOST,
                    now =
                        Clock.System
                            .now(),
                )
                countResult(RESULT_ABORTED)
            }

            is AiSummaryExecutionResult.Summarized -> {
                catchingFailure {
                    completeAiSummaryService.complete(result.completion)
                }.onSuccess { completionResult ->
                    log.info(
                        "[WORKER] Job has been successful for job=$jobId, link=${result.linkId}, folderKeptAfterMove=${completionResult.folderKeptAfterMove}",
                    )
                    countResult(if (completionResult.schedulingFailed) RESULT_ERROR else RESULT_COMPLETED)
                }.onFailure {
                    log.warn("[WORKER] AI summary completion failed. jobId=$jobId", it)
                    fail(jobId = jobId, reasonDetail = AiFailureDetail.SAVE_FAILED)
                }
            }

            is AiSummaryExecutionResult.Failed -> {
                log.warn("AI summary failed. jobId={}, reason={}", result.jobId, result.reasonDetail)
                fail(jobId = result.jobId, reasonDetail = result.reasonDetail)
            }
        }
    }

    private suspend fun fail(
        jobId: Long,
        reasonDetail: AiFailureDetail,
    ) {
        failAiSummaryService.fail(
            jobId = jobId,
            reasonDetail = reasonDetail,
            now =
                Clock.System
                    .now(),
        )
        countResult(RESULT_FAILED)
    }

    private suspend fun refreshPending() {
        pending.set(countPendingAiSummaryJobsService.count())
    }

    private fun countResult(result: String) {
        Counter
            .builder(RESULT_METRIC)
            .tag("result", result)
            .register(meterRegistry)
            .increment()
    }

    private companion object {
        const val DISPATCHER_NAME = "ai-summary-worker"
        const val IN_FLIGHT_METRIC = "ai_summary_in_flight"
        const val PENDING_METRIC = "ai_summary_pending"
        const val RESULT_METRIC = "ai_summary_results"
        const val RESULT_COMPLETED = "completed"
        const val RESULT_FAILED = "failed"
        const val RESULT_EXPIRED = "expired"
        const val RESULT_SKIPPED = "skipped"
        const val RESULT_ABORTED = "aborted"
        const val RESULT_ERROR = "error"
    }
}
