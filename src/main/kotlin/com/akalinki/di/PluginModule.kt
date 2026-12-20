package com.akalinki.di

import com.akalinki.common.error.ApiExceptionHandler
import com.akalinki.config.AppleConfig
import com.akalinki.config.CorsConfig
import com.akalinki.config.DocumentationConfig
import com.akalinki.config.GoogleConfig
import com.akalinki.config.HttpLoggingConfig
import com.akalinki.config.HttpPluginConfig
import com.akalinki.config.MonitoringConfig
import com.akalinki.config.SecurityConfig
import com.akalinki.config.boolean
import com.akalinki.config.int
import com.akalinki.config.optionalStringList
import com.akalinki.config.string
import com.akalinki.config.stringList
import io.ktor.server.config.ApplicationConfig
import io.micrometer.prometheusmetrics.PrometheusConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import org.koin.dsl.module
import org.slf4j.LoggerFactory

fun pluginModule(config: ApplicationConfig) =
    module {
        single {
            HttpPluginConfig(
                cors =
                    CorsConfig(
                        methods = config.stringList("http.cors.methods"),
                        headers = config.stringList("http.cors.headers"),
                        anyHost = config.boolean("http.cors.anyHost"),
                        hosts = config.optionalStringList("http.cors.hosts"),
                        extensionIds = config.optionalStringList("http.cors.extensionIds"),
                        allowCredentials = config.boolean("http.cors.allowCredentials"),
                        allowNonSimpleContentTypes = config.boolean("http.cors.allowNonSimpleContentTypes"),
                    ),
                defaultHeaders =
                    mapOf(
                        config.string("http.defaultHeaders.engine.name") to
                            config.string("http.defaultHeaders.engine.value"),
                    ),
            )
        }

        single {
            DocumentationConfig(
                openApiPath = config.string("http.documentation.openApiPath"),
                swaggerPath = config.string("http.documentation.swaggerPath"),
                redocPath = config.string("http.documentation.redocPath"),
                // Swagger UI is served everywhere except production (APP_ENV=prod). OpenAPI/Redoc stay on.
                swaggerEnabled = (System.getenv("APP_ENV") ?: "dev").lowercase() != "prod",
            )
        }

        single {
            MonitoringConfig(
                metricsPath = config.string("monitoring.metricsPath"),
                httpLogging =
                    HttpLoggingConfig(
                        slowThresholdMs =
                            config
                                .int("logging.http.slowThresholdMs")
                                .toLong(),
                        maxLength = config.int("logging.http.maxLength"),
                        traceIdLength = config.int("logging.http.traceIdLength"),
                        sensitiveKeys = config.stringList("logging.http.sensitiveKeys"),
                    ),
            )
        }

        single { ApiExceptionHandler(log = LoggerFactory.getLogger("com.akalinki.api-error")) }

        single { SecurityConfig.from(config) }

        single {
            AppleConfig.from(config)
        }

        single {
            GoogleConfig.from(config)
        }

        single {
            PrometheusMeterRegistry(PrometheusConfig.DEFAULT)
        }
    }
