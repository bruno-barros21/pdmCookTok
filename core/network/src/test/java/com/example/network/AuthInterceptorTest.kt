package com.example.network

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.TimeUnit

class AuthInterceptorTest {

    private fun executeThroughInterceptor(
        token: String?,
        initialRequest: Request = Request.Builder().url("http://10.0.2.2:8080/api/recipes").build()
    ): Request {
        var captured: Request? = null
        val interceptor = AuthInterceptor(object : AuthTokenProvider {
            override fun currentToken(): String? = token
        })
        val fakeChain = object : Interceptor.Chain {
            override fun request(): Request = initialRequest
            override fun proceed(request: Request): Response {
                captured = request
                return Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            override fun connection() = null
            override fun call() = throw UnsupportedOperationException()
            override fun connectTimeoutMillis(): Int = 5000
            override fun withConnectTimeout(timeout: Int, unit: TimeUnit) = this
            override fun readTimeoutMillis(): Int = 5000
            override fun withReadTimeout(timeout: Int, unit: TimeUnit) = this
            override fun writeTimeoutMillis(): Int = 5000
            override fun withWriteTimeout(timeout: Int, unit: TimeUnit) = this
        }
        interceptor.intercept(fakeChain)
        return captured!!
    }

    @Test
    fun authInterceptor_injectsBearerTokenWhenAuthenticated() {
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1c2VyXzEifQ.sig123"
        val processed = executeThroughInterceptor(token = jwt)
        assertEquals("Bearer $jwt", processed.header("Authorization"))
    }

    @Test
    fun authInterceptor_omitsAuthorizationHeaderInGuestMode() {
        val processed = executeThroughInterceptor(token = null)
        assertNull(processed.header("Authorization"))
    }

    @Test
    fun authInterceptor_preservesExplicitAuthorizationHeader() {
        val customReq = Request.Builder()
            .url("http://10.0.2.2:8080/api/users/user_1")
            .header("Authorization", "Bearer custom.jwt.token")
            .build()
        val processed = executeThroughInterceptor(
            token = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1c2VyXzIifQ.other",
            initialRequest = customReq
        )
        assertEquals("Bearer custom.jwt.token", processed.header("Authorization"))
    }
}
