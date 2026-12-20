package com.arcalinki.support.fixture

import com.arcalinki.ai.worker.AiSummaryWorker
import com.arcalinki.ai.worker.service.FailAiSummaryService
import com.arcalinki.ai.worker.service.ProcessAiSummaryService
import com.arcalinki.config.WorkerConfig
import com.arcalinki.support.ServiceTestEnvironment
import com.arcalinki.support.koinGet
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import kotlinx.coroutines.channels.Channel
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.minutes

fun createAiSummaryWorker(
    process: ProcessAiSummaryService = koinGet(),
    fail: FailAiSummaryService = koinGet(),
    meterRegistry: MeterRegistry = SimpleMeterRegistry(),
    channel: Channel<Long> = koinGet(),
): AiSummaryWorker =
    AiSummaryWorker(
        processAiSummaryService = process,
        recoverAiSummaryJobsService = koinGet(),
        countPendingAiSummaryJobsService = koinGet(),
        completeAiSummaryService = koinGet(),
        failAiSummaryService = fail,
        channel = channel,
        config =
            WorkerConfig(
                pollInterval =
                    RandomFixture
                        .randomInt(1, 10)
                        .minutes,
                importThumbnailConcurrency = RandomFixture.randomInt(1, 10),
                importThumbnailParallelism = RandomFixture.randomInt(1, 10),
                importThumbnailBatchSize = RandomFixture.randomInt(1, 100),
                aiSummaryParallelism = RandomFixture.randomInt(1, 10),
            ),
        meterRegistry = meterRegistry,
        traceIdLength = ServiceTestEnvironment.TRACE_ID_LENGTH,
        log = LoggerFactory.getLogger(AiSummaryWorker::class.java),
    )
