package ph.kuhadala.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ph.kuhadala.app.data.local.CartStore
import ph.kuhadala.app.data.local.SecureTokenStore
import ph.kuhadala.app.data.remote.ApiException
import ph.kuhadala.app.data.remote.ApiService
import ph.kuhadala.app.data.remote.AppJson
import ph.kuhadala.app.data.remote.ChangePasswordRequest
import ph.kuhadala.app.data.remote.ForgotPasswordRequest
import ph.kuhadala.app.data.remote.LinkPhoneRequest
import ph.kuhadala.app.data.remote.LoginRequest
import ph.kuhadala.app.data.remote.PhoneOtpRequest
import ph.kuhadala.app.data.remote.PhoneOtpRequestResponse
import ph.kuhadala.app.data.remote.PhoneOtpVerifyRequest
import ph.kuhadala.app.data.remote.SocialLoginRequest
import ph.kuhadala.app.data.remote.RefreshRequest
import ph.kuhadala.app.data.remote.RegisterRequest
import ph.kuhadala.app.data.remote.ResetPasswordRequest
import ph.kuhadala.app.data.remote.SessionDto
import ph.kuhadala.app.data.remote.apiCall
import ph.kuhadala.app.data.remote.apiCallUnit

enum class Role { CUSTOMER, STORE, RIDER, DISPATCHER, ADMIN }

sealed interface SessionState {
    data object Loading : SessionState
    data object LoggedOut : SessionState
    data class LoggedIn(val session: SessionDto) : SessionState {
        val role: Role? = runCatching { Role.valueOf(session.user.role) }.getOrNull()
    }
}

class AuthRepository(
    private val api: ApiService,
    private val tokens: SecureTokenStore,
    private val cart: CartStore,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    /** Called at launch: validates a saved session, falling back to the cached one when offline. */
    suspend fun restore() {
        if (!tokens.hasSession) {
            _state.value = SessionState.LoggedOut
            return
        }
        apiCall { api.me() }
            .onSuccess(::setSession)
            .onFailure { error ->
                val cached = tokens.cachedSessionJson?.let {
                    runCatching { AppJson.decodeFromString(SessionDto.serializer(), it) }.getOrNull()
                }
                val offline = (error as? ApiException)?.isNetwork == true
                _state.value = if (offline && cached != null && tokens.hasSession) SessionState.LoggedIn(cached) else {
                    tokens.clear()
                    SessionState.LoggedOut
                }
            }
    }

    suspend fun login(email: String, password: String): Result<Unit> = apiCall {
        val auth = api.login(LoginRequest(email.trim(), password))
        tokens.saveTokens(auth.tokens.accessToken, auth.tokens.refreshToken)
        setSession(api.me())
    }

    suspend fun register(fullName: String, email: String, phone: String, password: String): Result<Unit> = apiCall {
        val auth = api.register(RegisterRequest(fullName.trim(), email.trim(), phone.trim(), password))
        tokens.saveTokens(auth.tokens.accessToken, auth.tokens.refreshToken)
        setSession(api.me())
    }

    /** Re-reads the session (e.g. after a store renames itself). */
    suspend fun refreshSession() {
        apiCall { api.me() }.onSuccess(::setSession)
    }

    suspend fun changePassword(current: String, new: String): Result<Unit> =
        apiCallUnit { api.changePassword(ChangePasswordRequest(current, new)) }

    suspend fun forgotPassword(email: String): Result<Unit> =
        apiCallUnit { api.forgotPassword(ForgotPasswordRequest(email.trim())) }

    suspend fun resetPassword(email: String, code: String, newPassword: String): Result<Unit> =
        apiCallUnit { api.resetPassword(ResetPasswordRequest(email.trim(), code.trim(), newPassword)) }

    suspend fun requestPhoneOtp(phone: String, channel: String): Result<PhoneOtpRequestResponse> =
        apiCall { api.requestPhoneOtp(PhoneOtpRequest(phone.trim(), channel)) }

    suspend fun verifyPhoneOtp(phone: String, code: String, fullName: String?): Result<Unit> = apiCall {
        val auth = api.verifyPhoneOtp(PhoneOtpVerifyRequest(phone.trim(), code.trim(), fullName?.trim()?.ifBlank { null }))
        tokens.saveTokens(auth.tokens.accessToken, auth.tokens.refreshToken)
        setSession(api.me())
    }

    suspend fun socialLogin(
        provider: String,
        email: String? = null,
        fullName: String? = null,
        idToken: String? = null,
        accessToken: String? = null,
    ): Result<Unit> = apiCall {
        val auth = api.socialLogin(
            SocialLoginRequest(
                provider = provider,
                idToken = idToken,
                accessToken = accessToken,
                email = email?.trim(),
                fullName = fullName?.trim(),
            ),
        )
        tokens.saveTokens(auth.tokens.accessToken, auth.tokens.refreshToken)
        setSession(api.me())
    }

    suspend fun verifyAndLinkPhone(phone: String, code: String): Result<Unit> = apiCall {
        val updated = api.verifyAndLinkPhone(LinkPhoneRequest(phone.trim(), code.trim()))
        setSession(updated)
    }

    suspend fun appConfig() = apiCall { api.appConfig() }

    suspend fun logout() {
        tokens.refreshToken?.let { refresh -> apiCallUnit { api.logout(RefreshRequest(refresh)) } }
        endSession()
    }

    /** Called by the network layer when the refresh token is rejected. */
    fun onSessionExpired() {
        if (_state.value is SessionState.LoggedIn) endSession()
    }

    private fun endSession() {
        tokens.clear()
        cart.clear()
        _state.value = SessionState.LoggedOut
    }

    private fun setSession(session: SessionDto) {
        tokens.cachedSessionJson = AppJson.encodeToString(SessionDto.serializer(), session)
        _state.value = SessionState.LoggedIn(session)
    }
}
