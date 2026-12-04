package com.example.model

import com.example.engine.ClassScanSummary
import com.example.engine.ItemArchetype

enum class ModLoader(val displayLabel: String) {
    FORGE("Minecraft Forge"),
    NEOFORGE("NeoForge"),
    FABRIC("Fabric / Quilt"),
    LEGACY_FORGE("Legacy Forge (1.12)"),
    UNKNOWN("Paket Mod / Datapack")
}

data class JavaModMetadata(
    val modId: String,
    val displayName: String,
    val version: String,
    val description: String,
    val authors: String,
    val loader: ModLoader,
    val iconEntryPath: String? = null
)

enum class RecipeType(val label: String) {
    SHAPED("Shaped Crafting"),
    SHAPELESS("Shapeless Crafting"),
    SMELTING("Furnace Smelting"),
    BLASTING("Blast Furnace"),
    SMOKING("Smoker"),
    STONECUTTING("Stonecutter"),
    UNSUPPORTED("Tipe Khusus")
}

data class RecipeIngredient(
    val identifier: String,
    val isTag: Boolean = false
)

data class JavaRecipe(
    val id: String,
    val type: RecipeType,
    val pattern: List<String> = emptyList(),
    val keys: Map<String, RecipeIngredient> = emptyMap(),
    val ingredients: List<RecipeIngredient> = emptyList(),
    val resultItem: String = "",
    val resultCount: Int = 1,
    val rawJson: String = ""
)

data class ParsedItemInfo(
    val id: String,
    val displayName: String,
    val archetype: ItemArchetype,
    val textureEntryPath: String?
)

data class ParsedBlockInfo(
    val id: String,
    val displayName: String,
    val faceTextures: Map<String, String>,
    val lootDropItem: String? = null
)

data class JavaModAnalysis(
    val sourceFileName: String,
    val sourceSizeBytes: Long,
    val cachedJarPath: String,
    val metadata: JavaModMetadata,
    val itemInfos: List<ParsedItemInfo>,
    val blockInfos: List<ParsedBlockInfo>,
    val itemTextures: Map<String, String>,
    val blockTextures: Map<String, String>,
    val otherTextureCount: Int,
    val recipes: List<JavaRecipe>,
    val langEntries: Map<String, String>,
    val langMapsByLocale: Map<String, Map<String, String>>,
    val modItemTags: Map<String, List<String>>,
    val soundFiles: List<String>,
    val lootTableCount: Int,
    val classScan: ClassScanSummary,
    val modelCount: Int,
    val warnings: List<String>
) {
    val items: List<String> get() = itemInfos.map { it.id }
    val blocks: List<String> get() = blockInfos.map { it.id }
    val javaClassCount: Int get() = classScan.classCount
}

enum class AiModelOption(
    val modelId: String,
    val displayName: String,
    val isPaid: Boolean,
    val tierBadge: String,
    val summary: String
) {
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        isPaid = false,
        tierBadge = "GRATIS",
        summary = "Default: cepat, cerdas & akurat untuk porting Script API dan JSON."
    ),
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        isPaid = false,
        tierBadge = "GRATIS",
        summary = "Alternatif serbaguna tanpa biaya billing untuk blok, item & resep."
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        isPaid = false,
        tierBadge = "GRATIS",
        summary = "Ultra cepat & ringan untuk mod sederhana atau edit kode instan."
    ),
    GEMINI_4_ARGON(
        modelId = "gemini-4-argon",
        displayName = "Gemini 4 Argon Pro",
        isPaid = true,
        tierBadge = "BERBAYAR",
        summary = "Penalaran kompleks & arsitektur lanjutan (butuh Firebase Blaze)."
    );

    companion object {
        fun fromModelId(id: String?): AiModelOption =
            entries.firstOrNull { it.modelId == id } ?: GEMINI_4_HYDROGEN
    }
}

data class ConversionConfig(
    val packName: String,
    val namespace: String,
    val packVersion: String = "1.0.0",
    val targetBedrockVersion: String = "1.21.50",
    val convertItems: Boolean = true,
    val convertBlocks: Boolean = true,
    val convertRecipes: Boolean = true,
    val convertTextures: Boolean = true,
    val convertLang: Boolean = true,
    val convertSounds: Boolean = true,
    val includeScriptApi: Boolean = true,
    val cropAnimatedTextures: Boolean = true,
    val useAiProDevPorting: Boolean = true,
    val aiModelOption: AiModelOption = AiModelOption.GEMINI_4_HYDROGEN
)

enum class NoteSeverity {
    INFO,
    WARNING,
    ACTION_REQUIRED
}

data class CompatibilityNote(
    val title: String,
    val detail: String,
    val severity: NoteSeverity
)

data class AddonArchiveEntry(
    val path: String,
    val sizeBytes: Long,
    val isText: Boolean
)

data class ConversionResult(
    val id: String,
    val outputFilePath: String,
    val outputFileName: String,
    val outputSizeBytes: Long,
    val packName: String,
    val namespace: String,
    val sourceModName: String,
    val bpUuid: String,
    val rpUuid: String,
    val convertedItemsCount: Int,
    val convertedBlocksCount: Int,
    val convertedRecipesCount: Int,
    val convertedTexturesCount: Int,
    val convertedLangCount: Int,
    val convertedSoundsCount: Int,
    val generatedScriptApi: Boolean,
    val aiPoweredPort: Boolean = false,
    val usedAiModelLabel: String? = null,
    val createdAtMillis: Long,
    val compatibilityNotes: List<CompatibilityNote>,
    val entries: List<AddonArchiveEntry>
)
