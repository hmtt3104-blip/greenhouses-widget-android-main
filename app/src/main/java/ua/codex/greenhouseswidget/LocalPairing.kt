package ua.codex.greenhouseswidget

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal object LocalPairing {
    private const val ALIAS = "greenhouse_local_pairing_v1"
    private const val FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    data class Keys(val request: String, val response: String)

    @Synchronized
    fun load(context: Context): Keys? =
        context.getSharedPreferences(ALIAS, Context.MODE_PRIVATE).getString("pairing", null)
            ?.let { saved ->
                runCatching {
                    val (iv, encrypted) = saved.split('.', limit = 2)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, FLAGS)))
                    parse(String(cipher.doFinal(Base64.decode(encrypted, FLAGS)), Charsets.UTF_8))
                }.getOrNull()
            }

    @Synchronized
    fun save(context: Context, code: String) {
        val keys = parse(code)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal("${keys.request}:${keys.response}".toByteArray(Charsets.UTF_8))
        val saved = Base64.encodeToString(cipher.iv, FLAGS) + "." + Base64.encodeToString(encrypted, FLAGS)
        check(context.getSharedPreferences(ALIAS, Context.MODE_PRIVATE).edit().putString("pairing", saved).commit())
    }

    fun clear(context: Context) {
        context.getSharedPreferences(ALIAS, Context.MODE_PRIVATE).edit().remove("pairing").apply()
    }

    private fun parse(code: String): Keys {
        val parts = code.trim().split(':')
        require(parts.size == 2) { "Потрібен код сполучення Raspberry" }
        val first = Base64.decode(parts[0], FLAGS)
        val second = Base64.decode(parts[1], FLAGS)
        require(first.size == 32 && second.size == 32 && !first.contentEquals(second)) {
            "Невірний код сполучення Raspberry"
        }
        return Keys(Base64.encodeToString(first, FLAGS), Base64.encodeToString(second, FLAGS))
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
