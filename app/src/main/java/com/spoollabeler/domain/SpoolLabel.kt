package com.spoollabeler.domain

import java.time.Instant

private fun validText(value: String, limit: Int): Boolean =
    value.isNotBlank() && value.length <= limit && value.none(Char::isISOControl)

data class SpoolLabel(
    val colorName: String,
    val material: String,
    val uses: List<String>,
    val brand: String = "",
    val product: String = "",
    val createdAt: Instant = Instant.now(),
) {
    init {
        require(validText(colorName, 40)) { "Enter a color name of 1–40 characters." }
        require(validText(material, 24)) { "Enter the material printed on the label (up to 24 characters)." }
        require(uses.size in 2..3 && uses.all { validText(it, 24) }) { "Enter two or three short color uses (up to 24 characters each)." }
        require(uses.map { it.lowercase(java.util.Locale.ROOT) }.distinct().size == uses.size) { "Use different examples." }
        require(brand.isEmpty() || validText(brand, 64)) { "Brand must be at most 64 characters." }
        require(product.isEmpty() || validText(product, 64)) { "Product must be at most 64 characters." }
    }
}

data class LabelPhotoDraft(
    val colorName: String = "",
    val material: String = "",
    val uses: List<String> = listOf("", ""),
    val brand: String = "",
    val product: String = "",
    val evidence: String = "",
) {
    fun toLabel(): SpoolLabel = SpoolLabel(
        colorName.trim(), material.trim(), uses.map(String::trim).filter(String::isNotBlank), brand.trim(), product.trim(),
    )
}
