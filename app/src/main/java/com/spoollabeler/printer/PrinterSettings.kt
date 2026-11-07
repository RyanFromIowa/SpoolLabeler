package com.spoollabeler.printer

enum class PrinterPaper(val title: String, val twoColor: Boolean, val mediaType: Int, val mediaLength: Int) {
    DK_2251("DK-2251: 62 mm continuous black/red", true, 0x0a, 0),
    DK_1209("DK-1209: 62 × 29 mm die-cut", false, 0x0b, 29);

    val description: String
        get() = if (twoColor) "Black-only content; cuts at approximately 29 mm." else "Black-only content; one fixed-size label."
}

data class PrinterSettings(
    val address: String = "192.168.68.56",
    val paper: PrinterPaper = PrinterPaper.DK_2251,
) {
    fun validatedAddress(): String {
        val parts = address.trim().split('.')
        require(parts.size == 4 && parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all { it in '0'..'9' } && part.toInt() in 0..255
        }) { "Enter an IPv4 address such as 192.168.68.56, without http:// or a port." }
        require(parts.first().toInt() in 1..223) { "Enter the printer’s network address." }
        return parts.joinToString(".") { it.toInt().toString() }
    }
}
