package com.arcalinki.image.service

import com.arcalinki.common.error.BusinessException
import com.arcalinki.common.error.ErrorCode
import com.arcalinki.common.error.requireTrue
import com.arcalinki.common.transaction.TransactionRunner
import com.arcalinki.image.domain.ImageFile
import com.arcalinki.image.domain.ImagePurpose
import com.arcalinki.image.dto.UploadImageResponse
import com.arcalinki.image.storage.ImageStorage
import com.arcalinki.link.client.LinkPreviewCaller
import com.arcalinki.link.client.LinkPreviewExtraction
import com.arcalinki.link.client.LinkPreviewMode
import com.arcalinki.link.client.LinkPreviewSyncClient
import com.arcalinki.user.repository.UserRepository
import kotlinx.coroutines.CancellationException
import java.net.URI

class UploadImageService(
    private val tx: TransactionRunner,
    private val userRepository: UserRepository,
    private val imageStorage: ImageStorage,
    private val previewClient: LinkPreviewSyncClient,
    private val urlResolver: PreviewImageUrlResolver,
) {
    suspend fun upload(
        loginId: Long,
        purpose: String?,
        url: String?,
        bytes: ByteArray?,
    ): UploadImageResponse {
        tx.readOnly {
            userRepository.findById(loginId) ?: throw BusinessException(ErrorCode.IMAGE_OWNER_NOT_FOUND)
        }

        val imageUrl =
            when (val imagePurpose = purpose?.let(ImagePurpose::from) ?: ImagePurpose.PROFILE) {
                ImagePurpose.FAVICON -> collectFavicon(url = url, bytes = bytes)
                else -> uploadFile(purpose = imagePurpose, url = url, bytes = bytes)
            }

        return UploadImageResponse(url = imageUrl)
    }

    private suspend fun uploadFile(
        purpose: ImagePurpose,
        url: String?,
        bytes: ByteArray?,
    ): String {
        (url == null).requireTrue(ErrorCode.COMMON_BAD_REQUEST)

        val image = ImageFile.of(bytes ?: ByteArray(0))
        val key = purpose.newObjectKey(environment = urlResolver.environment, type = image.type)
        uploadFailingAs {
            imageStorage.upload(purpose = purpose, key = key, bytes = image.bytes, contentType = image.type.contentType)
        }

        return urlResolver.publicUrl(key)
    }

    private suspend fun collectFavicon(
        url: String?,
        bytes: ByteArray?,
    ): String {
        (bytes == null).requireTrue(ErrorCode.IMAGE_FILE_NOT_ALLOWED)
        val pageUrl = url?.takeIf(::isAbsoluteHttpUrl) ?: throw BusinessException(ErrorCode.IMAGE_URL_INVALID)

        val extraction =
            previewClient.extract(
                url = pageUrl,
                mode = LinkPreviewMode.FAVICON_ONLY,
                caller = LinkPreviewCaller.FAVICON_UPLOAD,
            )

        return (extraction as? LinkPreviewExtraction.Success)
            ?.result
            ?.faviconKey
            ?.let(urlResolver::faviconUrl)
            ?: throw BusinessException(ErrorCode.IMAGE_UPLOAD_FAILED)
    }

    private suspend fun <T> uploadFailingAs(block: suspend () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw BusinessException(ErrorCode.IMAGE_UPLOAD_FAILED, e)
        }

    private fun isAbsoluteHttpUrl(value: String): Boolean =
        runCatching { URI(value) }.getOrNull()?.let {
            it.isAbsolute && it.host != null && it.userInfo == null &&
                (
                    it.scheme
                        .equals("http", ignoreCase = true) ||
                        it.scheme
                            .equals("https", ignoreCase = true)
                )
        } ?: false
}
