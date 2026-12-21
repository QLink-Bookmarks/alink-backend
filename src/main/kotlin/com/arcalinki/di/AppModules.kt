package com.arcalinki.di

import io.ktor.server.config.ApplicationConfig

fun appModules(config: ApplicationConfig) =
    listOf(
        dataModule(config),
        transactionModule(),
        pluginModule(config),
        repositoryModule(),
        externalModule(config),
        workerModule(config),
        serviceModule(),
    )
