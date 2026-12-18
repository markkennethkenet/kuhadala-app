package ph.kuhadala.app.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the access and refresh tokens encrypted with an AES-256-GCM key that
 * lives in the Android Keystore (the key never leaves secure hardware where
 * available). The files are excluded from backups (see data_extraction_rules.xml).
 */
class SecureTokenStore(context: Context) {

    private val prefs = context.getSharedPreferences("kuhadala_session", Context.MODE_PRIVATE)
    private val lock = Any()

    @Volatile private var cachedAccess: String? = null
    @Volatile private var cachedRefresh: String? = null
    @Volatile private var loaded = false

    val accessToken: String? get() = ensureLoaded().let { cachedAccess }
    val refreshToken: String? get() = ensureLoaded().let { cachedRefresh }
    val hasSession: Boolean get() = refreshToken != null

    fun saveTokens(access: String, refresh: String) = synchronized(lock) {
        prefs.edit {
            putString(KEY_ACCESS, encrypt(access))
            putString(KEY_REFRESH, encrypt(refresh))
        }
        cachedAccess = access
        cachedRefresh = refresh
        loaded = true
    }

    /** Last known session (user + role context), used to start offline. Not secret. */
    var cachedSessionJson: String?
        get() = prefs.getString(KEY_SESSION, null)
        set(value) = prefs.edit { if (value == null) remove(KEY_SESSION) else putString(KEY_SESSION, value) }

    fun clear() = synchronized(lock) {
        prefs.edit { clear() }
        cachedAccess = null
        cachedRefresh = null
        loaded = true
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            cachedAccess = prefs.getString(KEY_ACCESS, null)?.let(::decrypt)
            cachedRefresh = prefs.getString(KEY_REFRESH, null)?.let(::decrypt)
            // A token that can no longer be decrypted (e.g. key invalidated) means the session is gone.
            if (cachedRefresh == null) prefs.edit { remove(KEY_ACCESS); remove(KEY_REFRESH) }
            loaded = true
        }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + sealed, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? = runCatching {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = bytes.copyOfRange(0, IV_LENGTH)
        val sealed = bytes.copyOfRange(IV_LENGTH, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(sealed), Charsets.UTF_8)
    }.getOrNull()

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "kuhadala_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val KEY_ACCESS = "access"
        const val KEY_REFRESH = "refresh"
        const val KEY_SESSION = "session"
    }
}
