package com.akalinki

import com.akalinki.ai.worker.AiSummaryWorker
import com.akalinki.bookmarkimport.worker.ImportThumbnailWorker
import com.akalinki.link.worker.LinkPreviewFillWorker
import com.akalinki.linkcontent.worker.LinkContentWorker
import com.akalinki.notification.worker.TaskScheduler
import com.akalinki.plugin.configureDocs
import com.akalinki.plugin.configureHttp
import com.akalinki.plugin.configureKoin
import com.akalinki.plugin.configureMonitoring
import com.akalinki.plugin.configureRequestValidation
import com.akalinki.plugin.configureResources
import com.akalinki.plugin.configureRouting
import com.akalinki.plugin.configureSecurity
import com.akalinki.plugin.configureSerialization
import com.akalinki.plugin.configureStatusPages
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
