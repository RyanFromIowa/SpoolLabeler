package com.spoollabeler

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import com.spoollabeler.ai.AiConfiguration
import com.spoollabeler.ai.AiService
import com.spoollabeler.ai.AiSettingsStore
import com.spoollabeler.ai.ColorUseSuggestions
import com.spoollabeler.domain.SpoolLabel
import com.spoollabeler.label.SpoolLabelRenderer
import java.io.File
import java.security.KeyStore

class LabelSmokeInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            val names = (listOf("Lavender Purple", "Tropical Turquoise", "Peach Pink", "Light Blue", "Translucent Purple", "Lemon Yellow", "Translucent Lavender Purple", "Light Olive Green", "Dark Sky Blue") +
                listOf("red", "pink", "orange", "yellow", "green", "blue", "purple", "brown", "gray", "black", "white", "olive green", "sky blue")
                    .flatMap { listOf(it, "light $it", "dark $it") }).distinct()
            val errors = mutableListOf<String>()
            val previews = mutableListOf<Bitmap>()
            names.forEachIndexed { index, name ->
                try {
                    val examples = ColorUseSuggestions.improve(name, listOf("Flowers", "Crafts"))
                    val bitmap = SpoolLabelRenderer.render(SpoolLabel(name, "PLA+", examples))
                    check(bitmap.width == 732 && bitmap.height == 343)
                    if (index < 3) previews.add(bitmap) else bitmap.recycle()
                } catch (failure: Exception) {
                    errors.add(name + ": " + failure.message)
                }
            }
            check(errors.isEmpty()) { errors.joinToString("; ") }
            val sheet = Bitmap.createBitmap(732, 343 * previews.size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            previews.forEachIndexed { index, bitmap -> canvas.drawBitmap(bitmap, 0f, index * 343f, null); bitmap.recycle() }
            File(targetContext.cacheDir, "label-layout-check.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
            sheet.recycle()
            checkSecureSettings()
            result.putString("stream", "Rendered " + names.size + " full-width labels; Keystore encryption, key isolation, forgetting and settings persistence verified. No photos sent or labels printed.\n")
            finish(Activity.RESULT_OK, result)
        } catch (failure: Exception) {
            result.putString("stream", "FAILED: " + failure.message + "\n")
            finish(Activity.RESULT_CANCELED, result)
        }
    }

    private fun checkSecureSettings() {
        val name = "label-ai-instrumentation-test"
        val store = AiSettingsStore(targetContext, name)
        val config = AiConfiguration(service = AiService.CUSTOM, endpoint = "https://example.invalid/v1/messages")
        val dummy = "not-a-real-api-key-for-local-test"
        try {
            store.save(config, dummy)
            check(store.active() == config)
            check(store.key(config) == dummy)
            check(!targetContext.getSharedPreferences(name, 0).all.values.joinToString().contains(dummy))
            check(store.key(config.copy(endpoint = "https://other.invalid/v1/messages")) == null)
            store.forgetKey(config)
            check(store.key(config) == null)
        } finally {
            targetContext.deleteSharedPreferences(name)
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry("spool-labeler-api-keys-v1.$name") }
        }
    }
}
