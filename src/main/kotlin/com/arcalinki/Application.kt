package com.arcalinki

import com.arcalinki.ai.worker.AiSummaryWorker
import com.arcalinki.bookmarkimport.worker.ImportThumbnailWorker
import com.arcalinki.link.worker.LinkPreviewFillWorker
import com.arcalinki.linkcontent.worker.LinkContentWorker
import com.arcalinki.notification.worker.TaskScheduler
import com.arcalinki.plugin.configureDocs
import com.arcalinki.plugin.configureHttp
import com.arcalinki.plugin.configureKoin
import com.arcalinki.plugin.configureMonitoring
import com.arcalinki.plugin.configureRequestValidation
import com.arcalinki.plugin.configureResources
import com.arcalinki.plugin.configureRouting
import com.arcalinki.plugin.configureSecurity
import com.arcalinki.plugin.configureSerialization
import com.arcalinki.plugin.configureStatusPages
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopping
import org.flywaydb.core.Flyway
import org.koin.ktor.ext.inject

fun main(args: Array<String>) {
    io.ktor.server.netty.EngineMain
        .main(args)
}

fun Application.module() {
    configureKoin()

    val flyway by inject<Flyway>()

    flyway.migrate()

    configureHttp()
    configureMonitoring()
    configureSerialization()
    configureSecurity()
    configureResources()
    configureDocs()
    configureStatusPages()
    configureRequestValidation()
    configureRouting()

    val aiSummaryWorker by inject<AiSummaryWorker>()
    aiSummaryWorker.start()

    val importThumbnailWorker by inject<ImportThumbnailWorker>()
    importThumbnailWorker.start()

    val linkContentWorker by inject<LinkContentWorker>()
    linkContentWorker.start()

    val linkPreviewFillWorker by inject<LinkPreviewFillWorker>()
    linkPreviewFillWorker.start()

    val taskScheduler by inject<TaskScheduler>()
    taskScheduler.start()
    monitor.subscribe(ApplicationStopping) {
        taskScheduler.stop()
        linkPreviewFillWorker.stop()
        linkContentWorker.stop()
        importThumbnailWorker.stop()
        aiSummaryWorker.stop()
    }
}
