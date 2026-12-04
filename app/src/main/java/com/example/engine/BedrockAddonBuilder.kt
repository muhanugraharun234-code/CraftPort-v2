package com.example.engine

import com.example.ai.AiBlockTuning
import com.example.ai.AiEntitySkeleton
import com.example.ai.AiItemTuning
import com.example.ai.AiPortingPlan
import com.example.model.AddonArchiveEntry
import com.example.model.CompatibilityNote
import com.example.model.ConversionConfig
import com.example.model.ConversionResult
import com.example.model.JavaModAnalysis
import com.example.model.JavaRecipe
import com.example.model.NoteSeverity
import com.example.model.ParsedItemInfo
import com.example.model.RecipeType
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class BedrockAddonBuilder {

    fun buildMcaddon(
        analysis: JavaModAnalysis,
        config: ConversionConfig,
        outputDir: File,
        aiPlan: AiPortingPlan? = null
    ): ConversionResult {
        if (!outputDir.exists()) outputDir.mkdirs()

        val safeNamespace = JavaModParser.sanitizeIdentifier(config.namespace)
            .ifEmpty { "custom_addon" }
        val safePackName = config.packName.trim().ifEmpty { analysis.metadata.displayName }
        val versionParts = parseSemver(config.packVersion)
        val minEngineParts = parseSemver(config.targetBedrockVersion)

        val bpUuid = UUID.randomUUID().toString()
        val bpModuleUuid = UUID.randomUUID().toString()
        val bpScriptModuleUuid = UUID.randomUUID().toString()
        val rpUuid = UUID.randomUUID().toString()
        val rpModuleUuid = UUID.randomUUID().toString()

        val bpRoot = "${safeNamespace}_BP"
        val rpRoot = "${safeNamespace}_RP"

        val id = UUID.randomUUID().toString().take(8)
        val fileSlug = JavaModParser.sanitizeIdentifier(safePackName).ifEmpty { safeNamespace }
        val outputFileName = "${fileSlug}_bedrock.mcaddon"
        val outputFile = File(outputDir, outputFileName)

        val sourceJar = File(analysis.cachedJarPath)
        val createdAt = System.currentTimeMillis()
        val writtenEntries = mutableListOf<AddonArchiveEntry>()

        var convertedItems = 0
        var convertedBlocks = 0
        var convertedRecipes = 0
        var convertedTextures = 0
        var convertedLang = 0
        var convertedSounds = 0
        var skippedRecipes = 0
        var croppedAnimatedCount = 0

        val itemTuningMap = aiPlan?.itemTunings?.associateBy { it.id }.orEmpty()
        val blockTuningMap = aiPlan?.blockTunings?.associateBy { it.id }.orEmpty()

        val shouldEmitScriptApi = (aiPlan != null && aiPlan.scriptApiJs.isNotBlank()) ||
            (config.includeScriptApi && (analysis.javaClassCount > 0 || analysis.itemInfos.isNotEmpty() || analysis.blockInfos.isNotEmpty()))

        val itemTextureData = linkedMapOf<String, Any>()
        val terrainTextureData = linkedMapOf<String, Any>()
        val blocksResourceJson = linkedMapOf<String, Any>(
            "format_version" to listOf(1, 1, 0)
        )

        val bedrockLangBuckets = linkedMapOf<String, MutableList<String>>()
        val enLines = bedrockLangBuckets.getOrPut("en_US") { mutableListOf() }
        enLines.add("pack.name=$safePackName")
        enLines.add("pack.description=${analysis.metadata.description.replace('\n', ' ')}")

        for (javaLocale in analysis.langMapsByLocale.keys) {
            val brLocale = toBedrockLocale(javaLocale)
            if (brLocale != null && brLocale !in bedrockLangBuckets) {
                bedrockLangBuckets[brLocale] = mutableListOf(
                    "pack.name=$safePackName",
                    "pack.description=${analysis.metadata.description.replace('\n', ' ')}"
                )
            }
        }

        ZipFile(sourceJar).use { sourceZip ->
            ZipOutputStream(FileOutputStream(outputFile)).use { zos ->

                fun writeBytes(path: String, bytes: ByteArray) {
                    val entry = ZipEntry(path)
                    zos.putNextEntry(entry)
                    zos.write(bytes)
                    zos.closeEntry()
                    val lower = path.lowercase(Locale.ROOT)
                    val isText = lower.endsWith(".json") ||
                        lower.endsWith(".lang") ||
                        lower.endsWith(".txt") ||
                        lower.endsWith(".js")
                    writtenEntries.add(
                        AddonArchiveEntry(
                            path = path,
                            sizeBytes = bytes.size.toLong(),
                            isText = isText
                        )
                    )
                }

                fun writeText(path: String, content: String) {
                    writeBytes(path, content.toByteArray(Charsets.UTF_8))
                }

                // 1. Pack icons (BP & RP)
                val iconBytes = extractOrGeneratePackIcon(sourceZip, analysis.metadata.iconEntryPath, safePackName)
                writeBytes("$bpRoot/pack_icon.png", iconBytes)
                writeBytes("$rpRoot/pack_icon.png", iconBytes)

                // 2. Manifests (BP -> RP unidirectional dependency)
                writeText(
                    "$bpRoot/manifest.json",
                    buildBpManifestJson(
                        name = "$safePackName (BP)",
                        description = "Behavior Pack hasil porting ModForge dari ${analysis.metadata.displayName}",
                        headerUuid = bpUuid,
                        moduleUuid = bpModuleUuid,
                        scriptModuleUuid = bpScriptModuleUuid,
                        includeScriptApi = shouldEmitScriptApi,
                        version = versionParts,
                        minEngine = minEngineParts,
                        rpDependencyUuid = rpUuid
                    )
                )

                writeText(
                    "$rpRoot/manifest.json",
                    buildRpManifestJson(
                        name = "$safePackName (RP)",
                        description = "Resource Pack hasil porting ModForge dari ${analysis.metadata.displayName}",
                        headerUuid = rpUuid,
                        moduleUuid = rpModuleUuid,
                        version = versionParts,
                        minEngine = minEngineParts
                    )
                )

                // 3. Items & Item Textures (with AI Pro-Dev tuning if available)
                if (config.convertItems) {
                    for (itemInfo in analysis.itemInfos) {
                        val iconKey = "${safeNamespace}_${itemInfo.id}"
                        writeText(
                            "$bpRoot/items/${itemInfo.id}.json",
                            buildBedrockItemJson(
                                formatVersion = config.targetBedrockVersion,
                                identifier = "$safeNamespace:${itemInfo.id}",
                                iconKey = iconKey,
                                itemInfo = itemInfo,
                                tuning = itemTuningMap[itemInfo.id]
                            )
                        )
                        convertedItems++

                        if (config.convertLang) {
                            addLangEntriesForId(
                                buckets = bedrockLangBuckets,
                                javaLocales = analysis.langMapsByLocale,
                                oldNamespace = analysis.metadata.modId,
                                newNamespace = safeNamespace,
                                id = itemInfo.id,
                                javaPrefix = "item",
                                bedrockPrefix = "item",
                                fallbackName = itemInfo.displayName
                            )
                            convertedLang++
                        }

                        if (config.convertTextures) {
                            val texEntryPath = itemInfo.textureEntryPath
                            val rpTexPath = "textures/items/${itemInfo.id}"
                            val written = writeNormalizedTexture(
                                sourceZip = sourceZip,
                                entryPath = texEntryPath,
                                targetArchivePath = "$rpRoot/$rpTexPath.png",
                                cropAnimated = config.cropAnimatedTextures,
                                writeBytes = ::writeBytes
                            )
                            if (written.first) convertedTextures++
                            if (written.second) croppedAnimatedCount++

                            itemTextureData[iconKey] = mapOf("textures" to rpTexPath)
                        }
                    }
                }

                // 4. Blocks, Multi-face Textures, Loot Tables & RP/blocks.json
                if (config.convertBlocks) {
                    val copiedBlockPngs = hashSetOf<String>()
                    for (blockInfo in analysis.blockInfos) {
                        val lootPath = "loot_tables/blocks/${blockInfo.id}.json"
                        val faceTextureKeys = linkedMapOf<String, String>()

                        if (config.convertTextures && blockInfo.faceTextures.isNotEmpty()) {
                            for ((face, entryPath) in blockInfo.faceTextures) {
                                val texName = if (face == "*") {
                                    blockInfo.id
                                } else {
                                    "${blockInfo.id}_$face"
                                }
                                val texKey = "${safeNamespace}_$texName"
                                val rpTexPath = "textures/blocks/$texName"
                                faceTextureKeys[face] = texKey
                                terrainTextureData[texKey] = mapOf("textures" to rpTexPath)

                                if (copiedBlockPngs.add(rpTexPath)) {
                                    val written = writeNormalizedTexture(
                                        sourceZip = sourceZip,
                                        entryPath = entryPath,
                                        targetArchivePath = "$rpRoot/$rpTexPath.png",
                                        cropAnimated = config.cropAnimatedTextures,
                                        writeBytes = ::writeBytes
                                    )
                                    if (written.first) convertedTextures++
                                    if (written.second) croppedAnimatedCount++
                                }
                            }
                        }

                        if (faceTextureKeys.isEmpty()) {
                            val fallbackKey = "${safeNamespace}_${blockInfo.id}"
                            faceTextureKeys["*"] = fallbackKey
                            terrainTextureData[fallbackKey] = mapOf("textures" to "textures/blocks/${blockInfo.id}")
                        }

                        writeText(
                            "$bpRoot/blocks/${blockInfo.id}.json",
                            buildBedrockBlockJson(
                                formatVersion = config.targetBedrockVersion,
                                identifier = "$safeNamespace:${blockInfo.id}",
                                faceTextureKeys = faceTextureKeys,
                                lootTablePath = lootPath,
                                tuning = blockTuningMap[blockInfo.id]
                            )
                        )
                        val mappedDrop = blockInfo.lootDropItem?.let {
                            JavaToBedrockMapper.mapIngredientOrResult(
                                rawId = it,
                                isTag = false,
                                oldNamespace = analysis.metadata.modId,
                                newNamespace = safeNamespace,
                                modItemTags = analysis.modItemTags
                            )
                        }?.takeIf { it.isNotBlank() } ?: "$safeNamespace:${blockInfo.id}"

                        writeText("$bpRoot/$lootPath", buildBlockLootTableJson(mappedDrop))

                        val primaryFaceTex = faceTextureKeys["*"]
                            ?: faceTextureKeys["up"]
                            ?: faceTextureKeys.values.first()
                        blocksResourceJson["$safeNamespace:${blockInfo.id}"] = mapOf(
                            "sound" to "stone",
                            "textures" to primaryFaceTex
                        )
                        convertedBlocks++

                        if (config.convertLang) {
                            addLangEntriesForId(
                                buckets = bedrockLangBuckets,
                                javaLocales = analysis.langMapsByLocale,
                                oldNamespace = analysis.metadata.modId,
                                newNamespace = safeNamespace,
                                id = blockInfo.id,
                                javaPrefix = "block",
                                bedrockPrefix = "tile",
                                fallbackName = blockInfo.displayName
                            )
                            convertedLang++
                        }
                    }
                }

                // 5. Entities from AI Pro-Dev skeleton
                if (aiPlan != null && aiPlan.entitySkeletons.isNotEmpty()) {
                    for (entity in aiPlan.entitySkeletons) {
                        val safeEntityId = JavaModParser.sanitizeIdentifier(entity.id)
                        if (safeEntityId.isEmpty()) continue
                        writeText(
                            "$bpRoot/entities/$safeEntityId.json",
                            buildBedrockEntityJson(safeNamespace, safeEntityId, entity)
                        )
                        if (config.convertLang) {
                            bedrockLangBuckets["en_US"]?.add("entity.$safeNamespace:$safeEntityId.name=${entity.displayName}")
                        }
                    }
                }

                // 6. Texture Atlases & RP/blocks.json
                if (config.convertTextures) {
                    val itemAtlas = linkedMapOf(
                        "resource_pack_name" to safeNamespace,
                        "texture_name" to "atlas.items",
                        "texture_data" to itemTextureData
                    )
                    writeText("$rpRoot/textures/item_texture.json", JsonCodec.stringify(itemAtlas))

                    val terrainAtlas = linkedMapOf(
                        "resource_pack_name" to safeNamespace,
                        "texture_name" to "atlas.terrain",
                        "padding" to 8,
                        "num_mip_levels" to 4,
                        "texture_data" to terrainTextureData
                    )
                    writeText("$rpRoot/textures/terrain_texture.json", JsonCodec.stringify(terrainAtlas))

                    if (convertedBlocks > 0) {
                        writeText("$rpRoot/blocks.json", JsonCodec.stringify(blocksResourceJson))
                    }
                }

                // 7. Recipes
                if (config.convertRecipes) {
                    for (recipe in analysis.recipes) {
                        val bedrockRecipeJson = convertRecipeToBedrock(
                            recipe = recipe,
                            oldNamespace = analysis.metadata.modId,
                            newNamespace = safeNamespace,
                            modItemTags = analysis.modItemTags
                        )
                        if (bedrockRecipeJson != null) {
                            writeText("$bpRoot/recipes/${recipe.id}.json", bedrockRecipeJson)
                            convertedRecipes++
                        } else {
                            skippedRecipes++
                        }
                    }
                }

                // 8. Language Files
                if (config.convertLang) {
                    val localeList = bedrockLangBuckets.keys.toList()
                    writeText("$rpRoot/texts/languages.json", JsonCodec.stringify(localeList))
                    for ((locale, lines) in bedrockLangBuckets) {
                        writeText("$rpRoot/texts/$locale.lang", lines.joinToString("\n") + "\n")
                    }
                }

                // 9. Sounds (.ogg)
                if (config.convertSounds && analysis.soundFiles.isNotEmpty()) {
                    val soundDefs = linkedMapOf<String, Any>()
                    for (soundPath in analysis.soundFiles) {
                        val fileName = soundPath.substringAfterLast('/')
                        val stem = JavaModParser.sanitizeIdentifier(fileName.substringBeforeLast('.'))
                        if (stem.isEmpty()) continue
                        val targetSoundPath = "sounds/$safeNamespace/$fileName"
                        val soundBytes = readZipBytes(sourceZip, soundPath)
                        if (soundBytes != null) {
                            writeBytes("$rpRoot/$targetSoundPath", soundBytes)
                            soundDefs["$safeNamespace.$stem"] = linkedMapOf(
                                "category" to "neutral",
                                "sounds" to listOf(
                                    mapOf("name" to targetSoundPath.substringBeforeLast('.'))
                                )
                            )
                            convertedSounds++
                        }
                    }
                    if (convertedSounds > 0) {
                        val rootSoundJson = linkedMapOf(
                            "format_version" to "1.14.0",
                            "sound_definitions" to soundDefs
                        )
                        writeText("$rpRoot/sounds/sound_definitions.json", JsonCodec.stringify(rootSoundJson))
                    }
                }

                // 10. Script API @minecraft/server (AI Pro-Dev or fallback stub)
                if (shouldEmitScriptApi) {
                    val jsCode = aiPlan?.scriptApiJs?.takeIf { it.isNotBlank() }
                        ?: buildScriptApiStub(safePackName, safeNamespace, analysis)
                    writeText("$bpRoot/scripts/main.js", jsCode)
                }
            }
        }

        val notes = buildCompatibilityNotes(
            analysis = analysis,
            convertedRecipes = convertedRecipes,
            skippedRecipes = skippedRecipes,
            convertedItems = convertedItems,
            convertedBlocks = convertedBlocks,
            croppedAnimatedCount = croppedAnimatedCount,
            generatedScriptApi = shouldEmitScriptApi,
            aiPlan = aiPlan
        )

        val result = ConversionResult(
            id = id,
            outputFilePath = outputFile.absolutePath,
            outputFileName = outputFileName,
            outputSizeBytes = outputFile.length(),
            packName = safePackName,
            namespace = safeNamespace,
            sourceModName = analysis.metadata.displayName,
            bpUuid = bpUuid,
            rpUuid = rpUuid,
            convertedItemsCount = convertedItems,
            convertedBlocksCount = convertedBlocks,
            convertedRecipesCount = convertedRecipes,
            convertedTexturesCount = convertedTextures,
            convertedLangCount = convertedLang,
            convertedSoundsCount = convertedSounds,
            generatedScriptApi = shouldEmitScriptApi,
            aiPoweredPort = aiPlan != null,
            usedAiModelLabel = if (aiPlan != null) {
                "${config.aiModelOption.displayName} (${config.aiModelOption.tierBadge})"
            } else {
                null
            },
            createdAtMillis = createdAt,
            compatibilityNotes = notes,
            entries = writtenEntries.sortedBy { it.path }
        )

        saveSidecarMetadata(result)
        return result
    }

    /**
     * Replaces or adds a text entry inside an existing .mcaddon archive on disk
     * so live AI edits in InspectorScreen persist inside the exported .mcaddon.
     */
    fun updateEntryInMcaddon(
        result: ConversionResult,
        entryPath: String,
        newTextContent: String
    ): ConversionResult {
        val originalFile = File(result.outputFilePath)
        val tempFile = File(originalFile.parentFile, "${originalFile.name}.tmp")
        val newBytes = newTextContent.toByteArray(Charsets.UTF_8)

        ZipFile(originalFile).use { zip ->
            ZipOutputStream(FileOutputStream(tempFile)).use { zos ->
                var replaced = false
                val enumEntries = zip.entries()
                while (enumEntries.hasMoreElements()) {
                    val entry = enumEntries.nextElement()
                    if (entry.isDirectory) continue
                    zos.putNextEntry(ZipEntry(entry.name))
                    if (entry.name == entryPath) {
                        zos.write(newBytes)
                        replaced = true
                    } else {
                        zip.getInputStream(entry).use { it.copyTo(zos) }
                    }
                    zos.closeEntry()
                }
                if (!replaced) {
                    zos.putNextEntry(ZipEntry(entryPath))
                    zos.write(newBytes)
                    zos.closeEntry()
                }
            }
        }

        if (originalFile.exists()) originalFile.delete()
        tempFile.renameTo(originalFile)

        val updatedEntries = readArchiveEntries(originalFile)
        val updatedResult = result.copy(
            outputSizeBytes = originalFile.length(),
            entries = updatedEntries
        )
        saveSidecarMetadata(updatedResult)
        return updatedResult
    }

    fun loadSavedConversions(outputDir: File): List<ConversionResult> {
        if (!outputDir.exists()) return emptyList()
        val metaFiles = outputDir.listFiles { file ->
            file.isFile && file.name.endsWith(".meta.json")
        } ?: return emptyList()

        return metaFiles.mapNotNull { metaFile ->
            runCatching {
                val json = JsonCodec.parseObject(metaFile.readText(Charsets.UTF_8)) ?: return@mapNotNull null
                val outputPath = json.str("outputFilePath") ?: return@mapNotNull null
                val mcaddonFile = File(outputPath)
                if (!mcaddonFile.exists()) {
                    metaFile.delete()
                    return@mapNotNull null
                }
                val entries = readArchiveEntries(mcaddonFile)
                val notes = json.arr("compatibilityNotes")?.mapNotNull { item ->
                    val n = item as? Map<*, *> ?: return@mapNotNull null
                    CompatibilityNote(
                        title = n["title"] as? String ?: "",
                        detail = n["detail"] as? String ?: "",
                        severity = NoteSeverity.valueOf(n["severity"] as? String ?: "INFO")
                    )
                }.orEmpty()
                ConversionResult(
                    id = json.str("id") ?: "",
                    outputFilePath = outputPath,
                    outputFileName = json.str("outputFileName") ?: mcaddonFile.name,
                    outputSizeBytes = mcaddonFile.length(),
                    packName = json.str("packName") ?: "",
                    namespace = json.str("namespace") ?: "",
                    sourceModName = json.str("sourceModName") ?: "",
                    bpUuid = json.str("bpUuid") ?: "",
                    rpUuid = json.str("rpUuid") ?: "",
                    convertedItemsCount = json.num("convertedItemsCount")?.toInt() ?: 0,
                    convertedBlocksCount = json.num("convertedBlocksCount")?.toInt() ?: 0,
                    convertedRecipesCount = json.num("convertedRecipesCount")?.toInt() ?: 0,
                    convertedTexturesCount = json.num("convertedTexturesCount")?.toInt() ?: 0,
                    convertedLangCount = json.num("convertedLangCount")?.toInt() ?: 0,
                    convertedSoundsCount = json.num("convertedSoundsCount")?.toInt() ?: 0,
                    generatedScriptApi = json["generatedScriptApi"] as? Boolean ?: false,
                    aiPoweredPort = json["aiPoweredPort"] as? Boolean ?: false,
                    usedAiModelLabel = json.str("usedAiModelLabel"),
                    createdAtMillis = json.num("createdAtMillis")?.toLong() ?: 0L,
                    compatibilityNotes = notes,
                    entries = entries
                )
            }.getOrNull()
        }.sortedByDescending { it.createdAtMillis }
    }

    fun deleteConversion(result: ConversionResult) {
        val file = File(result.outputFilePath)
        if (file.exists()) file.delete()
        val metaFile = File("${result.outputFilePath}.meta.json")
        if (metaFile.exists()) metaFile.delete()
    }

    fun readEntryText(mcaddonPath: String, entryPath: String): String {
        val file = File(mcaddonPath)
        if (!file.exists()) return "File arsip tidak ditemukan."
        return runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry(entryPath) ?: return "Entri tidak ditemukan."
                zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
        }.getOrElse { "Gagal membaca konten: ${it.message}" }
    }

    private fun writeNormalizedTexture(
        sourceZip: ZipFile,
        entryPath: String?,
        targetArchivePath: String,
        cropAnimated: Boolean,
        writeBytes: (String, ByteArray) -> Unit
    ): Pair<Boolean, Boolean> {
        if (entryPath == null) return false to false
        val raw = readZipBytes(sourceZip, entryPath) ?: return false to false
        val (finalBytes, wasCropped) = if (cropAnimated) {
            PngHelper.normalizeTexturePng(raw)
        } else {
            raw to false
        }
        writeBytes(targetArchivePath, finalBytes)
        return true to wasCropped
    }

    private fun addLangEntriesForId(
        buckets: MutableMap<String, MutableList<String>>,
        javaLocales: Map<String, Map<String, String>>,
        oldNamespace: String,
        newNamespace: String,
        id: String,
        javaPrefix: String,
        bedrockPrefix: String,
        fallbackName: String
    ) {
        val key = "$bedrockPrefix.$newNamespace:$id.name"
        val enName = lookupLocalizedName(javaLocales["en_us"], oldNamespace, id, javaPrefix) ?: fallbackName
        buckets["en_US"]?.add("$key=$enName")

        for ((javaLocale, map) in javaLocales) {
            val brLocale = toBedrockLocale(javaLocale) ?: continue
            if (brLocale == "en_US") continue
            val localized = lookupLocalizedName(map, oldNamespace, id, javaPrefix) ?: enName
            buckets[brLocale]?.add("$key=$localized")
        }
    }

    private fun lookupLocalizedName(
        langMap: Map<String, String>?,
        oldNamespace: String,
        id: String,
        javaPrefix: String
    ): String? {
        if (langMap == null) return null
        return langMap["$javaPrefix.$oldNamespace.$id"]
            ?: langMap["tile.$oldNamespace.$id.name"]
            ?: langMap["item.$oldNamespace.$id.name"]
    }

    private fun toBedrockLocale(javaLocale: String): String? {
        val parts = javaLocale.lowercase(Locale.ROOT).split('_')
        return if (parts.size == 2 && parts[0].length == 2 && parts[1].length == 2) {
            "${parts[0]}_${parts[1].uppercase(Locale.ROOT)}"
        } else {
            null
        }
    }

    private fun readArchiveEntries(file: File): List<AddonArchiveEntry> {
        val list = mutableListOf<AddonArchiveEntry>()
        ZipFile(file).use { zip ->
            val enumEntries = zip.entries()
            while (enumEntries.hasMoreElements()) {
                val entry = enumEntries.nextElement()
                if (entry.isDirectory) continue
                val lower = entry.name.lowercase(Locale.ROOT)
                val isText = lower.endsWith(".json") ||
                    lower.endsWith(".lang") ||
                    lower.endsWith(".txt") ||
                    lower.endsWith(".js")
                list.add(
                    AddonArchiveEntry(
                        path = entry.name,
                        sizeBytes = entry.size.coerceAtLeast(0L),
                        isText = isText
                    )
                )
            }
        }
        return list.sortedBy { it.path }
    }

    private fun saveSidecarMetadata(result: ConversionResult) {
        val metaFile = File("${result.outputFilePath}.meta.json")
        val notesArr = result.compatibilityNotes.map { note ->
            linkedMapOf(
                "title" to note.title,
                "detail" to note.detail,
                "severity" to note.severity.name
            )
        }
        val root = linkedMapOf(
            "id" to result.id,
            "outputFilePath" to result.outputFilePath,
            "outputFileName" to result.outputFileName,
            "packName" to result.packName,
            "namespace" to result.namespace,
            "sourceModName" to result.sourceModName,
            "bpUuid" to result.bpUuid,
            "rpUuid" to result.rpUuid,
            "convertedItemsCount" to result.convertedItemsCount,
            "convertedBlocksCount" to result.convertedBlocksCount,
            "convertedRecipesCount" to result.convertedRecipesCount,
            "convertedTexturesCount" to result.convertedTexturesCount,
            "convertedLangCount" to result.convertedLangCount,
            "convertedSoundsCount" to result.convertedSoundsCount,
            "generatedScriptApi" to result.generatedScriptApi,
            "aiPoweredPort" to result.aiPoweredPort,
            "usedAiModelLabel" to result.usedAiModelLabel,
            "createdAtMillis" to result.createdAtMillis,
            "compatibilityNotes" to notesArr
        )
        metaFile.writeText(JsonCodec.stringify(root), Charsets.UTF_8)
    }

    private fun buildBpManifestJson(
        name: String,
        description: String,
        headerUuid: String,
        moduleUuid: String,
        scriptModuleUuid: String,
        includeScriptApi: Boolean,
        version: List<Int>,
        minEngine: List<Int>,
        rpDependencyUuid: String
    ): String {
        val modules = mutableListOf<Map<String, Any>>(
            linkedMapOf(
                "type" to "data",
                "uuid" to moduleUuid,
                "version" to version
            )
        )
        val dependencies = mutableListOf<Map<String, Any>>(
            linkedMapOf(
                "uuid" to rpDependencyUuid,
                "version" to version
            )
        )
        if (includeScriptApi) {
            modules.add(
                linkedMapOf(
                    "type" to "script",
                    "language" to "javascript",
                    "uuid" to scriptModuleUuid,
                    "entry" to "scripts/main.js",
                    "version" to version
                )
            )
            dependencies.add(
                linkedMapOf(
                    "module_name" to "@minecraft/server",
                    "version" to "1.14.0"
                )
            )
        }
        val root = linkedMapOf(
            "format_version" to 2,
            "header" to linkedMapOf(
                "name" to name,
                "description" to description,
                "uuid" to headerUuid,
                "version" to version,
                "min_engine_version" to minEngine
            ),
            "modules" to modules,
            "dependencies" to dependencies
        )
        return JsonCodec.stringify(root)
    }

    private fun buildRpManifestJson(
        name: String,
        description: String,
        headerUuid: String,
        moduleUuid: String,
        version: List<Int>,
        minEngine: List<Int>
    ): String {
        val root = linkedMapOf(
            "format_version" to 2,
            "header" to linkedMapOf(
                "name" to name,
                "description" to description,
                "uuid" to headerUuid,
                "version" to version,
                "min_engine_version" to minEngine
            ),
            "modules" to listOf(
                linkedMapOf(
                    "type" to "resources",
                    "uuid" to moduleUuid,
                    "version" to version
                )
            )
        )
        return JsonCodec.stringify(root)
    }

    private fun buildBedrockItemJson(
        formatVersion: String,
        identifier: String,
        iconKey: String,
        itemInfo: ParsedItemInfo,
        tuning: AiItemTuning?
    ): String {
        val isLegacyIcon = formatVersion.startsWith("1.19")
        val isModern121 = formatVersion.startsWith("1.21")

        val iconComponent: Any = when {
            isModern121 -> mapOf("textures" to mapOf("default" to iconKey))
            isLegacyIcon -> iconKey
            else -> mapOf("texture" to iconKey)
        }

        val components = linkedMapOf<String, Any>(
            "minecraft:icon" to iconComponent,
            "minecraft:display_name" to mapOf("value" to itemInfo.displayName)
        )

        var menuCat = "items"
        var menuGroup: String? = null

        when (itemInfo.archetype) {
            ItemArchetype.SWORD -> {
                menuCat = "equipment"
                menuGroup = "itemGroup.name.sword"
                components["minecraft:max_stack_size"] = 1
                components["minecraft:hand_equipped"] = true
                components["minecraft:durability"] = mapOf("max_durability" to (tuning?.maxDurability ?: 1561))
                components["minecraft:damage"] = mapOf("value" to (tuning?.damage ?: 7))
                components["minecraft:enchantable"] = mapOf("slot" to "sword", "value" to 14)
            }
            ItemArchetype.PICKAXE -> {
                menuCat = "equipment"
                menuGroup = "itemGroup.name.pickaxe"
                components["minecraft:max_stack_size"] = 1
                components["minecraft:hand_equipped"] = true
                components["minecraft:durability"] = mapOf("max_durability" to (tuning?.maxDurability ?: 1561))
                components["minecraft:damage"] = mapOf("value" to (tuning?.damage ?: 5))
                components["minecraft:enchantable"] = mapOf("slot" to "pickaxe", "value" to 14)
                components["minecraft:digger"] = mapOf(
                    "use_efficiency" to true,
                    "destroy_speeds" to listOf(
                        mapOf("block" to mapOf("tags" to "query.any_tag('stone', 'metal')"), "speed" to 8)
                    )
                )
            }
            ItemArchetype.AXE -> {
                menuCat = "equipment"
                menuGroup = "itemGroup.name.axe"
                components["minecraft:max_stack_size"] = 1
                components["minecraft:hand_equipped"] = true
                components["minecraft:durability"] = mapOf("max_durability" to (tuning?.maxDurability ?: 1561))
                components["minecraft:damage"] = mapOf("value" to (tuning?.damage ?: 8))
                components["minecraft:enchantable"] = mapOf("slot" to "axe", "value" to 14)
                components["minecraft:digger"] = mapOf(
                    "use_efficiency" to true,
                    "destroy_speeds" to listOf(
                        mapOf("block" to mapOf("tags" to "query.any_tag('wood', 'log')"), "speed" to 8)
                    )
                )
            }
            ItemArchetype.SHOVEL -> {
                menuCat = "equipment"
                menuGroup = "itemGroup.name.shovel"
                components["minecraft:max_stack_size"] = 1
                components["minecraft:hand_equipped"] = true
                components["minecraft:durability"] = mapOf("max_durability" to (tuning?.maxDurability ?: 1561))
                components["minecraft:damage"] = mapOf("value" to (tuning?.damage ?: 4))
                components["minecraft:enchantable"] = mapOf("slot" to "shovel", "value" to 14)
                components["minecraft:digger"] = mapOf(
                    "use_efficiency" to true,
                    "destroy_speeds" to listOf(
                        mapOf("block" to mapOf("tags" to "query.any_tag('dirt', 'sand', 'gravel')"), "speed" to 8)
                    )
                )
            }
            ItemArchetype.HOE -> {
                menuCat = "equipment"
                menuGroup = "itemGroup.name.hoe"
                components["minecraft:max_stack_size"] = 1
                components["minecraft:hand_equipped"] = true
                components["minecraft:durability"] = mapOf("max_durability" to (tuning?.maxDurability ?: 1561))
                components["minecraft:damage"] = mapOf("value" to (tuning?.damage ?: 4))
                components["minecraft:enchantable"] = mapOf("slot" to "hoe", "value" to 14)
            }
            ItemArchetype.HELMET, ItemArchetype.CHESTPLATE, ItemArchetype.LEGGINGS, ItemArchetype.BOOTS -> {
                menuCat = "equipment"
                val (slot, protection, dur) = when (itemInfo.archetype) {
                    ItemArchetype.HELMET -> Triple("slot.armor.head", 3, 363)
                    ItemArchetype.CHESTPLATE -> Triple("slot.armor.chest", 8, 528)
                    ItemArchetype.LEGGINGS -> Triple("slot.armor.legs", 6, 495)
                    else -> Triple("slot.armor.feet", 3, 429)
                }
                components["minecraft:max_stack_size"] = 1
                components["minecraft:durability"] = mapOf("max_durability" to (tuning?.maxDurability ?: dur))
                components["minecraft:wearable"] = mapOf("slot" to slot, "protection" to protection)
            }
            ItemArchetype.FOOD -> {
                menuCat = "nature"
                components["minecraft:max_stack_size"] = 64
                components["minecraft:food"] = mapOf(
                    "nutrition" to (tuning?.nutrition ?: 6),
                    "saturation_modifier" to 0.6,
                    "can_always_eat" to false
                )
                components["minecraft:use_animation"] = "eat"
                components["minecraft:use_modifiers"] = mapOf(
                    "use_duration" to 1.6,
                    "movement_modifier" to 0.35
                )
            }
            ItemArchetype.STANDARD -> {
                components["minecraft:max_stack_size"] = 64
            }
        }

        val menuCategoryMap = linkedMapOf<String, Any>("category" to menuCat)
        if (menuGroup != null) menuCategoryMap["group"] = menuGroup

        val root = linkedMapOf(
            "format_version" to formatVersion,
            "minecraft:item" to linkedMapOf(
                "description" to linkedMapOf(
                    "identifier" to identifier,
                    "menu_category" to menuCategoryMap
                ),
                "components" to components
            )
        )
        return JsonCodec.stringify(root)
    }

    private fun buildBedrockBlockJson(
        formatVersion: String,
        identifier: String,
        faceTextureKeys: Map<String, String>,
        lootTablePath: String,
        tuning: AiBlockTuning?
    ): String {
        val materialInstances = linkedMapOf<String, Any>()
        if (faceTextureKeys.containsKey("*")) {
            materialInstances["*"] = mapOf(
                "texture" to faceTextureKeys.getValue("*"),
                "render_method" to "opaque"
            )
        } else {
            val defaultTex = faceTextureKeys["north"] ?: faceTextureKeys.values.first()
            materialInstances["*"] = mapOf("texture" to defaultTex, "render_method" to "opaque")
            for ((face, texKey) in faceTextureKeys) {
                materialInstances[face] = mapOf("texture" to texKey, "render_method" to "opaque")
            }
        }

        val components = linkedMapOf<String, Any>()
        if (formatVersion.startsWith("1.19")) {
            components["minecraft:unit_cube"] = emptyMap<String, Any>()
        } else {
            components["minecraft:geometry"] = "minecraft:geometry.full_block"
        }
        components["minecraft:material_instances"] = materialInstances
        components["minecraft:destructible_by_mining"] = mapOf(
            "seconds_to_destroy" to (tuning?.secondsToDestroy ?: 1.5)
        )
        components["minecraft:destructible_by_explosion"] = mapOf(
            "explosion_resistance" to (tuning?.explosionResistance ?: 6.0)
        )
        tuning?.lightEmission?.coerceIn(0, 15)?.takeIf { it > 0 }?.let { light ->
            components["minecraft:light_emission"] = light
        }
        components["minecraft:loot"] = lootTablePath

        val root = linkedMapOf(
            "format_version" to formatVersion,
            "minecraft:block" to linkedMapOf(
                "description" to linkedMapOf(
                    "identifier" to identifier,
                    "menu_category" to mapOf("category" to "construction")
                ),
                "components" to components
            )
        )
        return JsonCodec.stringify(root)
    }

    private fun buildBedrockEntityJson(
        namespace: String,
        entityId: String,
        skeleton: AiEntitySkeleton
    ): String {
        val components = linkedMapOf<String, Any>(
            "minecraft:type_family" to mapOf("family" to listOf("mob", namespace)),
            "minecraft:health" to mapOf("value" to skeleton.health, "max" to skeleton.health),
            "minecraft:movement" to mapOf("value" to skeleton.movementSpeed),
            "minecraft:navigation.walk" to mapOf("can_path_over_water" to true),
            "minecraft:movement.basic" to emptyMap<String, Any>(),
            "minecraft:jump.static" to emptyMap<String, Any>(),
            "minecraft:physics" to emptyMap<String, Any>(),
            "minecraft:pushable" to mapOf("is_pushable" to true, "is_pushable_by_piston" to true),
            "minecraft:behavior.random_stroll" to mapOf("priority" to 6, "speed_multiplier" to 1.0),
            "minecraft:behavior.look_at_player" to mapOf("priority" to 7, "look_distance" to 8.0)
        )
        if (skeleton.attackDamage > 0) {
            components["minecraft:attack"] = mapOf("damage" to skeleton.attackDamage)
            components["minecraft:behavior.melee_attack"] = mapOf("priority" to 3)
        }
        val root = linkedMapOf(
            "format_version" to "1.20.80",
            "minecraft:entity" to linkedMapOf(
                "description" to linkedMapOf(
                    "identifier" to "$namespace:$entityId",
                    "is_spawnable" to true,
                    "is_summonable" to true
                ),
                "components" to components
            )
        )
        return JsonCodec.stringify(root)
    }

    private fun buildBlockLootTableJson(blockDropIdentifier: String): String {
        val root = mapOf(
            "pools" to listOf(
                mapOf(
                    "rolls" to 1,
                    "entries" to listOf(
                        mapOf(
                            "type" to "item",
                            "name" to blockDropIdentifier,
                            "weight" to 1
                        )
                    )
                )
            )
        )
        return JsonCodec.stringify(root)
    }

    private fun convertRecipeToBedrock(
        recipe: JavaRecipe,
        oldNamespace: String,
        newNamespace: String,
        modItemTags: Map<String, List<String>>
    ): String? {
        val mappedResult = JavaToBedrockMapper.mapIngredientOrResult(
            rawId = recipe.resultItem,
            isTag = false,
            oldNamespace = oldNamespace,
            newNamespace = newNamespace,
            modItemTags = modItemTags
        )
        if (mappedResult.isBlank()) return null

        return when (recipe.type) {
            RecipeType.SHAPED -> {
                val pattern = recipe.pattern.take(3).map { it.take(3) }.filter { it.isNotEmpty() }
                if (pattern.isEmpty() || recipe.keys.isEmpty()) return null
                val usedChars = pattern.flatMap { it.toList() }.filter { it != ' ' }.toSet()

                val keyJson = linkedMapOf<String, Any>()
                for ((sym, ing) in recipe.keys) {
                    val ch = sym.firstOrNull() ?: continue
                    if (ch !in usedChars) continue
                    val mapped = JavaToBedrockMapper.mapIngredientOrResult(
                        rawId = ing.identifier,
                        isTag = ing.isTag,
                        oldNamespace = oldNamespace,
                        newNamespace = newNamespace,
                        modItemTags = modItemTags
                    )
                    if (mapped.isNotBlank()) {
                        keyJson[sym] = mapOf("item" to mapped)
                    }
                }
                if (keyJson.isEmpty()) return null

                val root = linkedMapOf(
                    "format_version" to "1.20.10",
                    "minecraft:recipe_shaped" to linkedMapOf(
                        "description" to mapOf("identifier" to "$newNamespace:${recipe.id}"),
                        "tags" to listOf("crafting_table"),
                        "pattern" to pattern,
                        "key" to keyJson,
                        "result" to linkedMapOf(
                            "item" to mappedResult,
                            "count" to recipe.resultCount
                        )
                    )
                )
                JsonCodec.stringify(root)
            }

            RecipeType.SHAPELESS -> {
                if (recipe.ingredients.isEmpty()) return null
                val ingArr = recipe.ingredients.mapNotNull { ing ->
                    val mapped = JavaToBedrockMapper.mapIngredientOrResult(
                        rawId = ing.identifier,
                        isTag = ing.isTag,
                        oldNamespace = oldNamespace,
                        newNamespace = newNamespace,
                        modItemTags = modItemTags
                    )
                    if (mapped.isNotBlank()) mapOf("item" to mapped) else null
                }
                if (ingArr.isEmpty()) return null

                val root = linkedMapOf(
                    "format_version" to "1.20.10",
                    "minecraft:recipe_shapeless" to linkedMapOf(
                        "description" to mapOf("identifier" to "$newNamespace:${recipe.id}"),
                        "tags" to listOf("crafting_table"),
                        "ingredients" to ingArr,
                        "result" to linkedMapOf(
                            "item" to mappedResult,
                            "count" to recipe.resultCount
                        )
                    )
                )
                JsonCodec.stringify(root)
            }

            RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING -> {
                val inputIng = recipe.ingredients.firstOrNull() ?: return null
                val input = JavaToBedrockMapper.mapIngredientOrResult(
                    rawId = inputIng.identifier,
                    isTag = inputIng.isTag,
                    oldNamespace = oldNamespace,
                    newNamespace = newNamespace,
                    modItemTags = modItemTags
                )
                if (input.isBlank()) return null
                val tag = when (recipe.type) {
                    RecipeType.BLASTING -> "blast_furnace"
                    RecipeType.SMOKING -> "smoker"
                    else -> "furnace"
                }
                val root = linkedMapOf(
                    "format_version" to "1.20.10",
                    "minecraft:recipe_furnace" to linkedMapOf(
                        "description" to mapOf("identifier" to "$newNamespace:${recipe.id}"),
                        "tags" to listOf(tag),
                        "input" to input,
                        "output" to mappedResult
                    )
                )
                JsonCodec.stringify(root)
            }

            RecipeType.STONECUTTING, RecipeType.UNSUPPORTED -> null
        }
    }

    private fun buildScriptApiStub(
        packName: String,
        namespace: String,
        analysis: JavaModAnalysis
    ): String {
        val itemIdsJs = analysis.itemInfos.take(12).joinToString(", ") { "\"$namespace:${it.id}\"" }
        val hints = if (analysis.classScan.detectedHookHints.isNotEmpty()) {
            analysis.classScan.detectedHookHints.joinToString(", ")
        } else {
            "Item & Block Events"
        }
        return """
            import { world } from "@minecraft/server";

            // Dihasilkan oleh ModForge untuk: $packName ($namespace)
            // Deteksi kelas Java: ${analysis.javaClassCount} (.class) — Fitur: $hints
            const MOD_ITEMS = new Set([$itemIdsJs]);

            world.afterEvents.itemUse.subscribe((event) => {
              const { itemStack, source } = event;
              if (!itemStack || !MOD_ITEMS.has(itemStack.typeId)) return;

              if (itemStack.typeId.endsWith("_sword")) {
                source.onScreenDisplay?.setActionBar?.("§a" + itemStack.typeId + " aktif");
              }
            });
        """.trimIndent() + "\n"
    }

    private fun buildCompatibilityNotes(
        analysis: JavaModAnalysis,
        convertedRecipes: Int,
        skippedRecipes: Int,
        convertedItems: Int,
        convertedBlocks: Int,
        croppedAnimatedCount: Int,
        generatedScriptApi: Boolean,
        aiPlan: AiPortingPlan?
    ): List<CompatibilityNote> {
        val notes = mutableListOf<CompatibilityNote>()
        if (aiPlan != null) {
            notes.add(
                CompatibilityNote(
                    title = "Di-porting oleh AI Pro-Dev (Gemini)",
                    detail = if (aiPlan.architectNotes.isNotEmpty()) {
                        aiPlan.architectNotes.joinToString(" ")
                    } else {
                        "Script API @minecraft/server, parameter item/blok, dan entitas sudah disusun khusus sesuai mekanik mod."
                    },
                    severity = NoteSeverity.INFO
                )
            )
        }
        notes.add(
            CompatibilityNote(
                title = "Struktur BP & RP Siap Impor",
                detail = "Manifest Behavior Pack & Resource Pack memakai UUID v4 baru tanpa dependensi melingkar sehingga aman diimpor di Minecraft Bedrock.",
                severity = NoteSeverity.INFO
            )
        )
        if (convertedItems > 0 || convertedBlocks > 0) {
            notes.add(
                CompatibilityNote(
                    title = "Komponen Item, Alat, & Blok Terpetakan",
                    detail = "$convertedItems item dan $convertedBlocks blok multi-sisi dipetakan ke atlas tekstur & loot table.",
                    severity = NoteSeverity.INFO
                )
            )
        }
        if (croppedAnimatedCount > 0) {
            notes.add(
                CompatibilityNote(
                    title = "$croppedAnimatedCount Tekstur Animasi Disesuaikan",
                    detail = "Sprite strip vertikal Java dipotong otomatis ke frame pertama agar rapi di Bedrock.",
                    severity = NoteSeverity.INFO
                )
            )
        }
        if (skippedRecipes > 0) {
            notes.add(
                CompatibilityNote(
                    title = "$skippedRecipes Resep Khusus Dilewati",
                    detail = "$convertedRecipes resep berhasil dikonversi dengan pemetaan tag Forge/Fabric.",
                    severity = NoteSeverity.WARNING
                )
            )
        }
        if (analysis.javaClassCount > 0 && aiPlan == null) {
            val scriptInfo = if (generatedScriptApi) {
                " Kerangka BP/scripts/main.js sudah disertakan."
            } else {
                ""
            }
            notes.add(
                CompatibilityNote(
                    title = "${analysis.javaClassCount} File Bytecode Java (.class)",
                    detail = "Aktifkan Mode AI Pro-Dev atau gunakan Inspektor Paket untuk melengkapi logika @minecraft/server.$scriptInfo",
                    severity = NoteSeverity.ACTION_REQUIRED
                )
            )
        }
        return notes
    }

    private fun readZipBytes(zipFile: ZipFile, entryPath: String): ByteArray? {
        val entry = zipFile.getEntry(entryPath) ?: return null
        return zipFile.getInputStream(entry).use { it.readBytes() }
    }

    private fun extractOrGeneratePackIcon(
        sourceZip: ZipFile,
        iconPath: String?,
        packName: String
    ): ByteArray {
        if (iconPath != null) {
            val bytes = readZipBytes(sourceZip, iconPath)
            if (bytes != null && bytes.isNotEmpty()) return bytes
        }
        return PngHelper.generatePackIconPng(packName)
    }

    private fun parseSemver(raw: String): List<Int> {
        val nums = Regex("""\d+""").findAll(raw)
            .mapNotNull { it.value.toIntOrNull() }
            .take(3)
            .toMutableList()
        while (nums.size < 3) nums.add(0)
        return nums
    }
}
