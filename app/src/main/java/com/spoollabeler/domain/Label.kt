package com.spoollabeler.domain

import java.time.Instant

enum class Material { PLA, PETG }

data class LabColor(val lightness: Double, val greenRed: Double, val blueYellow: Double) {
    init {
        require(lightness.isFinite() && lightness in 0.0..100.0)
        require(greenRed.isFinite() && blueYellow.isFinite())
    }
}

data class DemoLabel(
    val name: String,
    val uses: List<String>,
    val material: Material,
    val color: LabColor,
    val createdAt: Instant,
) {
    init {
        require(name in NamingVocabulary.allowedNames)
        require(uses.size in 2..3)
        require(uses.all { it.isNotBlank() && it.length <= 24 && it.none(Char::isISOControl) })
        require(uses.distinct().size == uses.size)
    }
}

object NamingVocabulary {
    private val basicNames = setOf(
        "red", "pink", "orange", "yellow", "green", "blue", "purple", "brown", "gray",
    )
    val allowedNames: Set<String> = basicNames + basicNames.flatMap { name ->
        listOf("light $name", "dark $name")
    } + setOf("black", "white", "olive green", "sky blue")
}

enum class DemoSample(val displayName: String, val uses: List<String>, val color: LabColor) {
    GREEN("green", listOf("Leaves", "Grass"), LabColor(55.0, -40.0, 30.0)),
    PINK("pink", listOf("Pink icing", "Pink candy"), LabColor(80.0, 25.0, 5.0)),
    BROWN("brown", listOf("Tree bark", "Milk chocolate"), LabColor(40.0, 15.0, 25.0)),
    LIGHT_GREEN("light green", listOf("Young leaves", "Light green apples"), LabColor(80.0, -30.0, 35.0));

    fun label(material: Material, createdAt: Instant): DemoLabel =
        DemoLabel(displayName, uses, material, color, createdAt)
}

data class DemoSession(
    val material: Material = Material.PLA,
    val preview: DemoLabel? = null,
    val printSimulated: Boolean = false,
) {
    fun selectMaterial(selected: Material): DemoSession =
        copy(material = selected, preview = null, printSimulated = false)

    fun selectSample(sample: DemoSample, createdAt: Instant): DemoSession =
        copy(preview = sample.label(material, createdAt), printSimulated = false)

    fun simulatePrint(): DemoSession =
        if (preview == null || printSimulated) this else copy(printSimulated = true)

    fun nextSpool(): DemoSession = copy(preview = null, printSimulated = false)
}
