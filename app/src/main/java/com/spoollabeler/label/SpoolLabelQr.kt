package com.spoollabeler.label

import com.spoollabeler.domain.SpoolLabel
import org.json.JSONArray
import org.json.JSONObject

object SpoolLabelQr {
    fun encode(label: SpoolLabel): String = JSONObject()
        .put("v", 1)
        .put("kind", "spool-labeler-label-photo")
        .put("source", "printed-label-user-reviewed")
        .put("color_name", label.colorName)
        .put("material", label.material)
        .put("color_uses", JSONArray(label.uses))
        .put("brand", label.brand)
        .put("product", label.product)
        .put("createdAt", label.createdAt.toString())
        .toString()
}
