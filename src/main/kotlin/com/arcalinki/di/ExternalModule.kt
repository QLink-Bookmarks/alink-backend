package com.arcalinki.di

import aws.sdk.kotlin.runtime.auth.credentials.StaticCredentialsProvider
import aws.sdk.kotlin.services.lambda.LambdaClient
import aws.sdk.kotlin.services.s3.S3Client
import aws.smithy.kotlin.runtime.auth.awscredentials.Credentials
import aws.smithy.kotlin.runtime.net.url.Url
import com.arcalinki.ai.client.AiClientRouter
import com.arcalinki.ai.client.claude.ClaudeSdkClient
import com.arcalinki.ai.client.gemini.GeminiSdkClient
import com.arcalinki.ai.client.openai.OpenAiSdkClient
import com.arcalinki.auth.client.AppleAuthResourceClient
import com.arcalinki.auth.client.AuthResourceClientRouter
import com.arcalinki.auth.client.GoogleAuthResourceClient
import com.arcalinki.auth.client.KakaoAuthResourceClient
import com.arcalinki.auth.client.NaverAuthResourceClient
import com.arcalinki.auth.client.OidcIdTokenVerifier
import com.arcalinki.common.crypto.ApiKeyCipher
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.config.AiSdkHttpTransport
import com.arcalinki.config.GeminiConfig
import com.arcalinki.config.LinkContentConfig
import com.arcalinki.config.LinkPreviewConfig
import com.arcalinki.config.MonitoringConfig
import com.arcalinki.config.NotificationConfig
import com.arcalinki.config.OpenAiConfig
import com.arcalinki.config.S3Config
import com.arcalinki.config.string
import com.arcalinki.image.service.PreviewImageUrlResolver
import com.arcalinki.image.storage.ImageStorage
import com.arcalinki.image.storage.S3ImageStorage
import com.arcalinki.link.client.LambdaLinkPreviewSyncClient
import com.arcalinki.link.client.LinkPreviewSyncClient
import com.arcalinki.linkcontent.client.LambdaLinkContentSyncClient
import com.arcalinki.linkcontent.client.LinkContentSyncClient
import com.arcalinki.plugin.ExternalHttpClientLogging
import com.arcalinki.push.client.ExpoPushClient
import com.arcalinki.push.client.FcmPushClient
import com.arcalinki.push.client.FirebaseInitializer
import com.arcalinki.push.client.PushNotificationSenderRouter
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.config.ApplicationConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import kotlinx.serialization.json.Json
import org.koin.dsl.module
import org.koin.dsl.onClose
import org.slf4j.LoggerFactory

fun externalModule(
    config: ApplicationConfig,
    s3Config: S3Config = S3Config.from(config),
) = module {
    val notificationConfig = NotificationConfig.from(config)

    single {
        val monitoringConfig = get<MonitoringConfig>()

        HttpClient(CIO) {
            followRedirects = false
            expectSuccess = false
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        encodeDefaults = true
                    },
                )
            }

            install(ExternalHttpClientLogging) {
                httpLogging = monitoringConfig.httpLogging
            }
        }
    }

    single {
        val keyBase64 =
            System
                .getenv("AI_API_KEY_ENCRYPTION_KEY_BASE64")
                ?.takeUnless { it.isBlank() }
                ?: config.string("security.aiApiKeyEncryptionKeyBase64")

        ApiKeyCipher(keyBase64 = keyBase64, invalidKeyErrorCode = ErrorCode.CONFIG_AI_API_KEY_ENCRYPTION_KEY_INVALID)
    }

    single { GeminiConfig(config) }

    single { OpenAiConfig(config) }

    single { AiSdkHttpTransport() } onClose { it?.close() }

    single { get<GeminiConfig>().client(get()) } onClose { it?.close() }

    single { get<OpenAiConfig>().client(get()) } onClose { it?.close() }

    single {
        GeminiSdkClient(client = get(), transport = get(), config = get())
    }

    single {
        val openAiConfig = get<OpenAiConfig>()
        OpenAiSdkClient(
            client = get(),
            transport = get(),
            webSearch = openAiConfig.webSearch,
        )
    }

    single {
        KakaoAuthResourceClient(
            httpClient = get(),
        )
    }

    single {
        GoogleAuthResourceClient(
            httpClient = get(),
            googleConfig = get(),
            idTokenVerifierLog = LoggerFactory.getLogger(OidcIdTokenVerifier::class.java),
        )
    }

    single {
        NaverAuthResourceClient(
            httpClient = get(),
        )
    }

    single {
        AppleAuthResourceClient(
            httpClient = get(),
            appleConfig = get(),
            idTokenVerifierLog = LoggerFactory.getLogger(OidcIdTokenVerifier::class.java),
        )
    }

    single {
        AuthResourceClientRouter(
            clients =
                listOf(
                    get<KakaoAuthResourceClient>(),
                    get<GoogleAuthResourceClient>(),
                    get<NaverAuthResourceClient>(),
                    get<AppleAuthResourceClient>(),
                ),
        )
    }

    registerClaude(config)

    single {
        AiClientRouter(
            clients =
                listOf(
                    get<GeminiSdkClient>(),
                    get<OpenAiSdkClient>(),
                    get<ClaudeSdkClient>(),
                ),
        )
    }

    single { LinkPreviewConfig.from(config) }

    single {
        val previewConfig = get<LinkPreviewConfig>()
        LambdaClient {
            region = previewConfig.region
            previewConfig.endpoint?.let { endpoint ->
                endpointUrl = Url.parse(endpoint)
                credentialsProvider = StaticCredentialsProvider(Credentials("local", "local"))
            }
        }
    }

    single<LinkPreviewSyncClient> {
        LambdaLinkPreviewSyncClient(
            lambdaClient = get(),
            config = get(),
            meterRegistry = get<PrometheusMeterRegistry>(),
            log = LoggerFactory.getLogger(LambdaLinkPreviewSyncClient::class.java),
        )
    }

    single { LinkContentConfig.from(config) }

    single<LinkContentSyncClient> {
        LambdaLinkContentSyncClient(
            lambdaClient = get(),
            config = get(),
            meterRegistry = get<PrometheusMeterRegistry>(),
            log = LoggerFactory.getLogger(LambdaLinkContentSyncClient::class.java),
        )
    }

    single {
        FirebaseInitializer(notificationConfig.fcm.serviceAccountJson)
    }

    single {
        get<FirebaseInitializer>().initializeIfConfigured()
        FcmPushClient(firebaseInitializer = get())
    }

    single {
        ExpoPushClient(
            httpClient = get(),
            sendUrl = notificationConfig.expo.sendUrl,
            accessToken = notificationConfig.expo.accessToken,
        )
    }

    single {
        PushNotificationSenderRouter(
            senders =
                listOf(
                    get<FcmPushClient>(),
                    get<ExpoPushClient>(),
                ),
        )
    }

    single { s3Config }

    single {
        buildS3Client(s3Config)
    }

    single<ImageStorage> {
        S3ImageStorage(
            s3Client = get(),
            config = s3Config,
        )
    }

    single {
        PreviewImageUrlResolver(config = s3Config)
    }
}

private fun buildS3Client(config: S3Config): S3Client =
    S3Client {
        region = config.region
        forcePathStyle = config.forcePathStyle

        config.endpoint?.let { endpoint ->
            endpointUrl = Url.parse(endpoint)
            credentialsProvider = StaticCredentialsProvider(Credentials("local", "local"))
        }
    }
