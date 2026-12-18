package ph.kuhadala.app.data.remote

import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import ph.kuhadala.app.BuildConfig
import ph.kuhadala.app.data.local.SecureTokenStore
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

val AppJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/**
 * Builds the HTTP stack: bearer-token injection, transparent refresh-token
 * rotation on 401, and the Retrofit API.
 */
class NetworkModule(
    baseUrl: String,
    private val tokenStore: SecureTokenStore,
    private val onSessionExpired: () -> Unit,
) {
    private val apiRoot = baseUrl.trimEnd('/') + "/api/v1/"
    private val converter = AppJson.asConverterFactory("application/json".toMediaType())

    private val logging = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        redactHeader("Authorization")
    }

    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(logging)
        .build()

    private val refreshApi: RefreshApi = Retrofit.Builder()
        .baseUrl(apiRoot)
        .client(baseClient)
        .addConverterFactory(converter)
        .build()
        .create(RefreshApi::class.java)

    val client: OkHttpClient = baseClient.newBuilder()
        .addInterceptor(AuthInterceptor())
        .authenticator(TokenAuthenticator())
        .build()

    val api: ApiService = Retrofit.Builder()
        .baseUrl(apiRoot)
        .client(client)
        .addConverterFactory(converter)
        .build()
        .create(ApiService::class.java)

    private inner class AuthInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val token = tokenStore.accessToken
            val request = if (token != null && chain.request().header("Authorization") == null) {
                chain.request().newBuilder().header("Authorization", "Bearer $token").build()
            } else {
                chain.request()
            }
            return chain.proceed(request)
        }
    }

    /**
     * On a 401 for an authenticated request, rotates the refresh token once and
     * retries. Concurrent 401s share one refresh: whoever arrives second sees
     * the new token and simply retries with it.
     */
    private inner class TokenAuthenticator : Authenticator {
        private val lock = Any()

        override fun authenticate(route: Route?, response: Response): Request? {
            val sent = response.request.header("Authorization")?.removePrefix("Bearer ") ?: return null
            if (response.priorResponse != null) return null // already retried once

            synchronized(lock) {
                val current = tokenStore.accessToken
                if (current != null && current != sent) return response.request.withToken(current)

                val refreshToken = tokenStore.refreshToken ?: run {
                    onSessionExpired()
                    return null
                }
                val result = try {
                    refreshApi.refresh(RefreshRequest(refreshToken)).execute()
                } catch (e: IOException) {
                    return null // offline: keep the session, the call fails as a network error
                }
                val tokens = result.body()?.tokens
                if (result.isSuccessful && tokens != null) {
                    tokenStore.saveTokens(tokens.accessToken, tokens.refreshToken)
                    return response.request.withToken(tokens.accessToken)
                }
                if (result.code() == 401) onSessionExpired()
                return null
            }
        }

        private fun Request.withToken(token: String) = newBuilder().header("Authorization", "Bearer $token").build()
    }

    /** Absolute URL for a server-relative upload path such as /uploads/products/x.jpg. */
    val imageBaseUrl: String = baseUrl.trimEnd('/')
}
