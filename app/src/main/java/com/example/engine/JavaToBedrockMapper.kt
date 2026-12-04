package com.example.engine

import java.util.Locale

enum class ItemArchetype(val label: String) {
    SWORD("Pedang / Senjata"),
    PICKAXE("Beliung (Pickaxe)"),
    AXE("Kapak (Axe)"),
    SHOVEL("Sekop (Shovel)"),
    HOE("Cangkul (Hoe)"),
    HELMET("Helm Armor"),
    CHESTPLATE("Baju Zirah"),
    LEGGINGS("Celana Zirah"),
    BOOTS("Sepatu Zirah"),
    FOOD("Makanan"),
    STANDARD("Item Umum")
}

object JavaToBedrockMapper {

    private val tagToBedrockItem = mapOf(
        "forge:ingots/iron" to "minecraft:iron_ingot",
        "c:iron_ingots" to "minecraft:iron_ingot",
        "forge:ingots/gold" to "minecraft:gold_ingot",
        "c:gold_ingots" to "minecraft:gold_ingot",
        "forge:ingots/copper" to "minecraft:copper_ingot",
        "c:copper_ingots" to "minecraft:copper_ingot",
        "forge:ingots/netherite" to "minecraft:netherite_ingot",
        "c:netherite_ingots" to "minecraft:netherite_ingot",
        "forge:gems/diamond" to "minecraft:diamond",
        "c:diamonds" to "minecraft:diamond",
        "forge:gems/emerald" to "minecraft:emerald",
        "c:emeralds" to "minecraft:emerald",
        "forge:gems/amethyst" to "minecraft:amethyst_shard",
        "forge:gems/quartz" to "minecraft:quartz",
        "forge:gems/lapis" to "minecraft:lapis_lazuli",
        "forge:rods/wooden" to "minecraft:stick",
        "c:wood_sticks" to "minecraft:stick",
        "minecraft:sticks" to "minecraft:stick",
        "forge:rods/blaze" to "minecraft:blaze_rod",
        "minecraft:planks" to "minecraft:planks",
        "forge:planks" to "minecraft:planks",
        "minecraft:logs" to "minecraft:log",
        "minecraft:logs_that_burn" to "minecraft:log",
        "forge:logs" to "minecraft:log",
        "forge:cobblestone" to "minecraft:cobblestone",
        "c:cobblestone" to "minecraft:cobblestone",
        "minecraft:stone_crafting_materials" to "minecraft:cobblestone",
        "minecraft:stone_tool_materials" to "minecraft:cobblestone",
        "forge:stone" to "minecraft:stone",
        "c:stone" to "minecraft:stone",
        "forge:obsidian" to "minecraft:obsidian",
        "c:obsidians" to "minecraft:obsidian",
        "forge:leather" to "minecraft:leather",
        "c:leather" to "minecraft:leather",
        "forge:string" to "minecraft:string",
        "c:strings" to "minecraft:string",
        "forge:feathers" to "minecraft:feather",
        "forge:gunpowder" to "minecraft:gunpowder",
        "forge:dusts/redstone" to "minecraft:redstone",
        "c:redstone_dusts" to "minecraft:redstone",
        "forge:dusts/glowstone" to "minecraft:glowstone_dust",
        "c:glowstone_dusts" to "minecraft:glowstone_dust",
        "forge:ender_pearls" to "minecraft:ender_pearl",
        "forge:slimeballs" to "minecraft:slime_ball",
        "forge:bones" to "minecraft:bone",
        "forge:glass" to "minecraft:glass",
        "forge:sand" to "minecraft:sand",
        "minecraft:coals" to "minecraft:coal",
        "forge:coal" to "minecraft:coal",
        "forge:nuggets/iron" to "minecraft:iron_nugget",
        "forge:nuggets/gold" to "minecraft:gold_nugget",
        "forge:storage_blocks/iron" to "minecraft:iron_block",
        "forge:storage_blocks/gold" to "minecraft:gold_block",
        "forge:storage_blocks/diamond" to "minecraft:diamond_block",
        "forge:storage_blocks/emerald" to "minecraft:emerald_block",
        "forge:storage_blocks/redstone" to "minecraft:redstone_block"
    )

    private val javaToBedrockVanillaId = mapOf(
        "minecraft:short_grass" to "minecraft:tallgrass",
        "minecraft:grass" to "minecraft:tallgrass",
        "minecraft:lily_of_the_valley" to "minecraft:red_flower",
        "minecraft:oak_planks" to "minecraft:planks",
        "minecraft:spruce_planks" to "minecraft:planks",
        "minecraft:birch_planks" to "minecraft:planks",
        "minecraft:jungle_planks" to "minecraft:planks",
        "minecraft:acacia_planks" to "minecraft:planks",
        "minecraft:dark_oak_planks" to "minecraft:planks",
        "minecraft:oak_log" to "minecraft:log",
        "minecraft:spruce_log" to "minecraft:log",
        "minecraft:birch_log" to "minecraft:log",
        "minecraft:jungle_log" to "minecraft:log",
        "minecraft:acacia_log" to "minecraft:log2",
        "minecraft:dark_oak_log" to "minecraft:log2",
        "minecraft:terracotta" to "minecraft:hardened_clay",
        "minecraft:bricks" to "minecraft:brick_block",
        "minecraft:nether_bricks" to "minecraft:nether_brick",
        "minecraft:magma_block" to "minecraft:magma",
        "minecraft:snow_block" to "minecraft:snow",
        "minecraft:clay" to "minecraft:clay",
        "minecraft:sugar_cane" to "minecraft:reeds",
        "minecraft:ender_eye" to "minecraft:ender_eye",
        "minecraft:fire_charge" to "minecraft:fireball",
        "minecraft:hay_block" to "minecraft:hay_block",
        "minecraft:rooted_dirt" to "minecraft:dirt_with_roots",
        "minecraft:enchanted_golden_apple" to "minecraft:appleEnchanted"
    )

    fun mapIngredientOrResult(
        rawId: String,
        isTag: Boolean,
        oldNamespace: String,
        newNamespace: String,
        modItemTags: Map<String, List<String>> = emptyMap()
    ): String {
        val cleaned = rawId.trim().removePrefix("#").lowercase(Locale.ROOT)
        if (cleaned.isEmpty()) return ""

        if (isTag || rawId.trim().startsWith("#") || cleaned.startsWith("forge:") || cleaned.startsWith("c:")) {
            tagToBedrockItem[cleaned]?.let { return it }
            modItemTags[cleaned]?.firstOrNull()?.let { resolved ->
                return mapIngredientOrResult(resolved, isTag = false, oldNamespace, newNamespace, modItemTags)
            }
            if (cleaned.startsWith("minecraft:")) {
                tagToBedrockItem[cleaned]?.let { return it }
            }
        }

        javaToBedrockVanillaId[cleaned]?.let { return it }

        return if (':' in cleaned) {
            val ns = cleaned.substringBefore(':')
            val id = JavaModParser.sanitizeIdentifier(cleaned.substringAfter(':'))
            when {
                ns == oldNamespace -> "$newNamespace:$id"
                ns == "minecraft" -> "minecraft:$id"
                ns == "forge" || ns == "c" -> {
                    val lastSeg = cleaned.substringAfterLast('/')
                    "minecraft:${JavaModParser.sanitizeIdentifier(lastSeg)}"
                }
                else -> "$ns:$id"
            }
        } else {
            val id = JavaModParser.sanitizeIdentifier(cleaned)
            javaToBedrockVanillaId["minecraft:$id"] ?: "minecraft:$id"
        }
    }

    fun classifyItem(itemId: String, modelParent: String?): ItemArchetype {
        val lower = itemId.lowercase(Locale.ROOT)
        val isHandheld = modelParent?.contains("handheld", ignoreCase = true) == true
        return when {
            lower.endsWith("_sword") || lower.contains("katana") || lower.contains("blade") || lower.contains("dagger") -> ItemArchetype.SWORD
            lower.endsWith("_pickaxe") || lower.contains("pickaxe") -> ItemArchetype.PICKAXE
            lower.endsWith("_axe") || lower.contains("battleaxe") -> ItemArchetype.AXE
            lower.endsWith("_shovel") || lower.contains("spade") -> ItemArchetype.SHOVEL
            lower.endsWith("_hoe") -> ItemArchetype.HOE
            lower.endsWith("_helmet") || lower.endsWith("_helm") || lower.endsWith("_hat") -> ItemArchetype.HELMET
            lower.endsWith("_chestplate") || lower.endsWith("_tunic") -> ItemArchetype.CHESTPLATE
            lower.endsWith("_leggings") || lower.endsWith("_pants") -> ItemArchetype.LEGGINGS
            lower.endsWith("_boots") || lower.endsWith("_shoes") -> ItemArchetype.BOOTS
            lower.contains("apple") || lower.contains("berry") || lower.contains("bread") ||
                lower.contains("stew") || lower.contains("soup") || lower.contains("pie") ||
                lower.contains("cookie") || lower.contains("candy") || lower.contains("cheese") ||
                lower.contains("steak") || lower.contains("cooked_") || lower.contains("burger") ||
                lower.contains("pizza") || lower.contains("cake") || lower.contains("fruit") -> ItemArchetype.FOOD
            isHandheld -> ItemArchetype.SWORD
            else -> ItemArchetype.STANDARD
        }
    }
}
