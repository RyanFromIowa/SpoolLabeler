package com.spoollabeler.ai

import java.util.Locale

object ColorUseSuggestions {
    private val vague = setOf("flowers", "purple flowers", "floral arrangements", "fairytale props", "fairy tale props", "fantasy props", "decor", "decorations", "crafts", "craft projects", "art projects", "toys", "clothing", "accessories", "fruit", "nature", "design accents", "graphic design", "decorative objects", "fairytale", "fairy tales")

    fun improve(colorName: String, examples: List<String>): List<String> {
        val name = colorName.lowercase(Locale.ROOT)
        val tokens = name.split(Regex("[^a-z]+")).toSet()
        val fallback = when {
            "olive" in tokens -> listOf("Army men", "Military vehicles")
            "lavender" in tokens || "lilac" in tokens -> listOf("Lavender blooms", "Lilac petals")
            "purple" in tokens || "violet" in tokens -> listOf("Purple grapes", "Eggplant skin")
            "peach" in tokens -> listOf("Peach skin", "Apricot flesh")
            "pink" in tokens -> listOf("Pink icing", "Cherry blossoms")
            "red" in tokens -> listOf("Blood", "Fire engines")
            "lime" in tokens -> listOf("Lime peel", "Tennis balls")
            "lemon" in tokens || "yellow" in tokens -> listOf("Lemons", "Sunflowers")
            "green" in tokens -> listOf("Grass", "Fresh leaves")
            "sky" in tokens || "light" in tokens && "blue" in tokens -> listOf("Clear summer sky", "Forget-me-not petals")
            "turquoise" in tokens || "teal" in tokens -> listOf("Turquoise stone", "Tropical shallows")
            "blue" in tokens || "cyan" in tokens -> listOf("Blueberries", "Blue road signs")
            "orange" in tokens -> listOf("Orange peel", "Traffic cones")
            "copper" in tokens -> listOf("Copper pipes", "Copper coins")
            "gold" in tokens || "golden" in tokens -> listOf("Gold coins", "Brass ornaments")
            "silver" in tokens -> listOf("Aluminum foil", "Steel utensils")
            "brown" in tokens -> listOf("Tree bark", "Milk chocolate")
            "black" in tokens -> listOf("Coal", "Rubber tires")
            "white" in tokens -> listOf("Snow", "White icing")
            "gray" in tokens || "grey" in tokens -> listOf("Concrete", "Weathered stone")
            else -> emptyList()
        }
        val specific = examples.filter { example ->
            val lower = example.trim().lowercase(Locale.ROOT)
            lower !in vague && !lower.contains("fairytale") && !lower.contains("fairy tale")
        }
        if (specific.size >= 2) return specific.take(3)
        return (specific + fallback).distinctBy { it.lowercase(Locale.ROOT) }.take(2)
    }
}
