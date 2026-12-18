package ph.kuhadala.app.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/** A failed API call, with a message that is safe to show to the user. */
class ApiException(
    val code: String,
    override val message: String,
    val httpStatus: Int? = null,
    val fieldErrors: Map<String, String> = emptyMap(),
) : Exception(message) {
    val isNetwork: Boolean get() = code == NETWORK
    val isUnauthorized: Boolean get() = httpStatus == 401

    companion object {
        const val NETWORK = "NETWORK_ERROR"
    }
}

private val errorJson = Json { ignoreUnknownKeys = true }

fun HttpException.toApiException(): ApiException = response().toApiException(code())

fun Response<*>?.toApiException(status: Int): ApiException {
    val raw = runCatching { this?.errorBody()?.string() }.getOrNull()
    val parsed = raw?.let { runCatching { errorJson.decodeFromString(ErrorEnvelope.serializer(), it) }.getOrNull() }
    return if (parsed != null) {
        ApiException(parsed.error.code, parsed.error.message, status, parsed.error.details?.fields.orEmpty())
    } else {
        val message = when (status) {
            401 -> "Your session has ended. Please log in again."
            403 -> "You do not have permission to do this."
            404 -> "We couldn't find what you were looking for."
            in 500..599 -> "The server had a problem. Please try again shortly."
            else -> "Something went wrong (error $status)."
        }
        ApiException("HTTP_$status", message, status)
    }
}

/**
 * Runs an API call and converts every failure into an [ApiException] inside a
 * [Result], so ViewModels never deal with Retrofit or IO exceptions directly.
 */
suspend fun <T> apiCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: HttpException) {
    Result.failure(e.toApiException())
} catch (e: IOException) {
    Result.failure(ApiException(ApiException.NETWORK, "Can't reach Kuhadala. Check your internet connection and try again."))
} catch (e: ApiException) {
    Result.failure(e)
} catch (e: Exception) {
    Result.failure(ApiException("UNEXPECTED", "Something unexpected happened. Please try again."))
}

/** For endpoints that return 204 No Content. */
suspend fun apiCallUnit(block: suspend () -> Response<Unit>): Result<Unit> = apiCall {
    val response = block()
    if (!response.isSuccessful) throw response.toApiException(response.code())
}

val Throwable.userMessage: String
    get() = (this as? ApiException)?.message ?: "Something went wrong. Please try again."
