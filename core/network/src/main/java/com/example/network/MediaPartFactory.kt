package com.example.network

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

object MediaPartFactory {
    fun createFilePart(
        bytes: ByteArray,
        fileName: String,
        mimeType: String
    ): MultipartBody.Part {
        val requestBody = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
        return MultipartBody.Part.createFormData("file", fileName, requestBody)
    }

    fun createTextPart(value: String): RequestBody =
        value.toRequestBody("text/plain".toMediaTypeOrNull())

    suspend fun uploadMediaBytes(
        api: CookTokApi,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        ownerId: String? = null
    ): MediaUploadResponseDto {
        val filePart = createFilePart(bytes, fileName, mimeType)
        val ownerPart = ownerId?.takeIf { it.isNotBlank() }?.let { createTextPart(it) }
        return api.uploadMedia(filePart, ownerPart)
    }
}
