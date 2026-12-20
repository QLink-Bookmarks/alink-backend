package com.akalinki.di

import aws.sdk.kotlin.runtime.auth.credentials.StaticCredentialsProvider
import aws.sdk.kotlin.services.lambda.LambdaClient
import aws.sdk.kotlin.services.s3.S3Client
import aws.smithy.kotlin.runtime.auth.awscredentials.Credentials
import aws.smithy.kotlin.runtime.net.url.Url
import com.akalinki.ai.client.AiClientRouter
import com.akalinki.ai.client.claude.ClaudeSdkClient
import com.akalinki.ai.client.gemini.GeminiSdkClient
import com.akalinki.ai.client.openai.OpenAiSdkClient
import com.akalinki.auth.client.AppleAuthResourceClient
import com.akalinki.auth.client.AuthResourceClientRouter
import com.akalinki.auth.client.GoogleAuthResourceClient
import com.akalinki.auth.client.KakaoAuthResourceClient
import com.akalinki.auth.client.NaverAuthResourceClient
import com.akalinki.auth.client.OidcIdTokenVerifier
import com.akalinki.common.crypto.ApiKeyCipher
import com.akalinki.common.error.ErrorCode
import com.akalinki.config.AiSdkHttpTransport
import com.akalinki.config.GeminiConfig
import com.akalinki.config.LinkContentConfig
import com.akalinki.config.LinkPreviewConfig
import com.akalinki.config.MonitoringConfig
import com.akalinki.config.NotificationConfig
import com.akalinki.config.OpenAiConfig
import com.akalinki.config.S3Config
import com.akalinki.config.string
import com.akalinki.image.service.PreviewImageUrlResolver
import com.akalinki.image.storage.ImageStorage
import com.akalinki.image.storage.S3ImageStorage
import com.akalinki.link.client.LambdaLinkPreviewSyncClient
import com.akalinki.link.client.LinkPreviewSyncClient
import com.akalinki.linkcontent.client.LambdaLinkContentSyncClient
import com.akalinki.linkcontent.client.LinkContentSyncClient
import com.akalinki.plugin.ExternalHttpClientLogging
import com.akalinki.push.client.ExpoPushClient
import com.akalinki.push.client.FcmPushClient
import com.akalinki.push.client.FirebaseInitializer
import com.akalinki.push.client.PushNotificationSenderRouter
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
