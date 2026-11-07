package com.spoollabeler.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AiSettingsStore(context: Context, preferenceName: String = "label-ai-settings") {
    private val preferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    private val keyAlias = if (preferenceName == "label-ai-settings") "spool-labeler-api-keys-v1" else "spool-labeler-api-keys-v1.$preferenceName"

    fun active(): AiConfiguration {
        val selected = runCatching { AiService.valueOf(preferences.getString("active", "LOCAL")!!) }.getOrDefault(AiService.LOCAL)
        return load(selected)
    }

    fun load(service: AiService): AiConfiguration {
        val defaults = AiConfiguration.defaults(service)
        val prefix = service.name + "."
        return defaults.copy(
            endpoint = preferences.getString(prefix + "endpoint", defaults.endpoint) ?: defaults.endpoint,
            model = preferences.getString(prefix + "model", defaults.model) ?: defaults.model,
            format = runCatching { AiApiFormat.valueOf(preferences.getString(prefix + "format", defaults.format.name)!!) }.getOrDefault(defaults.format),
            anthropicVersion = preferences.getString(prefix + "version", defaults.anthropicVersion) ?: defaults.anthropicVersion,
            maxTokens = preferences.getInt(prefix + "tokens", defaults.maxTokens),
        )
    }

    fun hasKey(config: AiConfiguration): Boolean = runCatching { preferences.contains("key." + config.credentialScope()) }.getOrDefault(false)

    fun key(config: AiConfiguration): String? {
        if (config.service == AiService.OFF) return null
        val scope = config.credentialScope()
        val encrypted = preferences.getString("key.$scope", null) ?: return null
        try {
            val parts = encrypted.split(':')
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
            cipher.updateAAD(scope.toByteArray(Charsets.UTF_8))
            return cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)).toString(Charsets.UTF_8)
        } catch (_: Exception) {
            throw IllegalStateException("The saved API key cannot be decrypted. Forget it and enter it again in AI settings.")
        }
    }

    fun save(config: AiConfiguration, replacementKey: String, forget: Boolean) {
        val edit = preferences.edit()
        if (config.service != AiService.OFF) {
            config.requestUrl()
            config.validateKey(replacementKey)
            val scope = config.credentialScope()
            if (forget) edit.remove("key.$scope")
            if (replacementKey.isNotEmpty()) {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, secretKey())
                cipher.updateAAD(scope.toByteArray(Charsets.UTF_8))
                val encrypted = cipher.doFinal(replacementKey.toByteArray(Charsets.UTF_8))
                edit.putString("key.$scope", Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(encrypted, Base64.NO_WRAP))
            }
        }
        val prefix = config.service.name + "."
        edit.putString("active", config.service.name)
            .putString(prefix + "endpoint", config.endpoint.trim())
            .putString(prefix + "model", config.model.trim())
            .putString(prefix + "format", config.format.name)
            .putString(prefix + "version", config.anthropicVersion.trim())
            .putInt(prefix + "tokens", config.maxTokens)
        check(edit.commit()) { "Could not save AI settings. Check device storage." }
    }

    fun forgetKey(config: AiConfiguration) {
        check(preferences.edit().remove("key." + config.credentialScope()).commit()) { "Could not forget the saved key." }
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
}
