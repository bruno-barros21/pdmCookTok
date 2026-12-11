package com.example.network

import android.util.Log
import com.google.gson.JsonParser
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

object NetworkErrorParser {
    fun toReadableMessage(throwable: Throwable): String {
        Log.e("CookTokNetwork", "API error: ${throwable.javaClass.simpleName}: ${throwable.message}", throwable)
        return when (throwable) {
            is HttpException -> {
                val rawBody = runCatching { throwable.response()?.errorBody()?.string() }.getOrNull()
                val serverError = rawBody?.let { body ->
                    runCatching {
                        JsonParser.parseString(body).asJsonObject.get("error")?.asString
                    }.getOrNull()
                }
                serverError?.takeIf { it.isNotBlank() } ?: when (throwable.code()) {
                    400 -> "Dados inválidos. Verifica os campos preenchidos."
                    401 -> "Username ou password incorretos."
                    404 -> "Recurso não encontrado no servidor."
                    409 -> "Este @username já está registado."
                    502, 503, 504 -> "Serviço temporariamente indisponível. Verifica os containers Docker."
                    else -> "Erro do servidor (HTTP ${throwable.code()})."
                }
            }
            is SocketTimeoutException ->
                "Tempo limite excedido ao ligar ao servidor CookTok. Verifica se o Docker está ativo."
            is ConnectException, is UnknownHostException, is IOException ->
                "Sem ligação ao servidor CookTok (10.0.2.2:8080). Verifica se o Docker Desktop está a correr."
            else ->
                throwable.message?.takeIf { it.isNotBlank() }
                    ?: "Erro inesperado ao comunicar com o servidor."
        }
    }
}
