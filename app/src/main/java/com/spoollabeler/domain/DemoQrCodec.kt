package com.spoollabeler.domain

import java.util.Locale

object DemoQrCodec {
    fun encode(label: DemoLabel): String = buildString {
        append("{\"v\":0,\"kind\":\"spool-labeler-demo\",\"demo\":true,")
        append("\"name\":\"").append(label.name).append("\",")
        append("\"material\":\"").append(label.material.name).append("\",")
        append("\"space\":\"CIELAB\",\"white\":\"D65\",\"observer\":\"2deg\",")
        append("\"lab\":[")
        append(String.format(Locale.ROOT, "%.2f,%.2f,%.2f", label.color.lightness, label.color.greenRed, label.color.blueYellow))
        append("],\"method\":\"synthetic-fixture\",\"createdAt\":\"")
        append(label.createdAt).append("\"}")
    }
}
