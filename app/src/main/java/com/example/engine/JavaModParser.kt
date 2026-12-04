package com.example.engine

import com.example.model.JavaModAnalysis
import com.example.model.JavaModMetadata
import com.example.model.JavaRecipe
import com.example.model.ModLoader
import com.example.model.ParsedBlockInfo
import com.example.model.ParsedItemInfo
import com.example.model.RecipeIngredient
import com.example.model.RecipeType
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

class JavaModParser {

    fun parseJar(jarFile: File, originalFileName: String): JavaModAnalysis {
        require(jarFile.exists() && jarFile.length() > 0L) {
            "File mod tidak ditemukan atau kosong."
        }

        val entryNames = mutableListOf<String>()
        val textContents = mutableMapOf<String, String>()
        val classBytesList = mutableListOf<Pair<String, ByteArray>>()

        ZipFile(jarFile).use { zip ->
            val enumeration = zip.entries()
            while (enumeration.hasMoreElements()) {
                val entry = enumeration.nextElement()
                if (entry.isDirectory) continue
                val name = sanitizeZipPath(entry.name) ?: continue
                entryNames.add(name)

                val lower = name.lowercase(Locale.ROOT)
                when {
                    lower.endsWith(".class") && entry.size in 1..262_144 -> {
                        runCatching {
                            zip.getInputStream(entry).use { input ->
                                classBytesList.add(name to input.readBytes())
                            }
                        }
                    }
                    lower == "meta-inf/mods.toml" ||
                        lower == "meta-inf/neoforge.mods.toml" ||
                        lower == "fabric.mod.json" ||
                        lower == "mcmod.info" ||
                        (lower.endsWith(".json") && entry.size in 1..524_288) ||
                        (lower.endsWith(".lang") && entry.size in 1..524_288) -> {
                        runCatching {
                            zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { reader ->
                                textContents[name] = reader.readText()
                            }
                        }
                    }
                }
            }
        }

        val classScan = ClassBytecodeScanner.scanClasses(classBytesList.asSequence())
        val detectedNamespaces = detectNamespaces(entryNames)
        val metadata = parseMetadata(entryNames, textContents, detectedNamespaces, originalFileName)
        val primaryNs = metadata.modId

        // Index all PNGs inside assets/<ns>/textures/...
        val allTexturePaths = entryNames.filter {
            val l = it.lowercase(Locale.ROOT)
            l.startsWith("assets/") && l.endsWith(".png")
        }
        val textureLookupByRef = buildTextureLookupMap(allTexturePaths)

        val itemTextures = linkedMapOf<String, String>()
        val blockTextures = linkedMapOf<String, String>()
        var otherTextures = 0
        val itemModelInfo = linkedMapOf<String, Pair<String?, String?>>() // id -> (parent, textureRef)
        val blockModelFaces = linkedMapOf<String, Map<String, String>>() // id -> face -> entryPath
        val soundFiles = mutableListOf<String>()
        val blockLootDrops = linkedMapOf<String, String>()
        var lootTableCount = 0
        var modelCount = 0

        for (path in entryNames) {
            val lower = path.lowercase(Locale.ROOT)
            if (lower.endsWith(".ogg")) soundFiles.add(path)
            if ((lower.contains("/loot_tables/") || lower.contains("/loot_table/")) && lower.endsWith(".json")) {
                lootTableCount++
                if (lower.contains("/blocks/")) {
                    val blockStem = sanitizeIdentifier(path.substringAfterLast('/').substringBeforeLast('.'))
                    val drop = textContents[path]?.let(::parseFirstLootDropItem)
                    if (blockStem.isNotEmpty() && !drop.isNullOrBlank()) {
                        blockLootDrops[blockStem] = drop
                    }
                }
            }

            if (lower.startsWith("assets/") && lower.endsWith(".png")) {
                val fileStem = sanitizeIdentifier(path.substringAfterLast('/').substringBeforeLast('.'))
                when {
                    lower.contains("/textures/item/") || lower.contains("/textures/items/") -> {
                        if (fileStem.isNotEmpty()) itemTextures.putIfAbsent(fileStem, path)
                    }
                    lower.contains("/textures/block/") || lower.contains("/textures/blocks/") -> {
                        if (fileStem.isNotEmpty()) blockTextures.putIfAbsent(fileStem, path)
                    }
                    lower.contains("/textures/") -> otherTextures++
                }
            }

            if (lower.startsWith("assets/") && lower.endsWith(".json")) {
                if (lower.contains("/models/item/")) {
                    modelCount++
                    val stem = sanitizeIdentifier(path.substringAfterLast('/').substringBeforeLast('.'))
                    if (stem.isNotEmpty()) {
                        val parsed = parseItemModel(textContents[path])
                        itemModelInfo[stem] = parsed
                        val refPath = parsed.second?.let { resolveTextureRef(it, primaryNs, textureLookupByRef) }
                        if (refPath != null) {
                            itemTextures.putIfAbsent(stem, refPath)
                        }
                    }
                } else if (lower.contains("/models/block/")) {
                    modelCount++
                    val stem = sanitizeIdentifier(path.substringAfterLast('/').substringBeforeLast('.'))
                    if (stem.isNotEmpty()) {
                        val faces = parseBlockModelFaces(textContents[path], primaryNs, textureLookupByRef)
                        if (faces.isNotEmpty()) {
                            blockModelFaces[stem] = faces
                            faces.values.firstOrNull()?.let { blockTextures.putIfAbsent(stem, it) }
                        } else {
                            blockModelFaces.putIfAbsent(stem, emptyMap())
                        }
                    }
                }
            }
        }

        val langMapsByLocale = parseLangMapsByLocale(textContents)
        val mergedLang = langMapsByLocale["en_us"]
            ?: langMapsByLocale.values.firstOrNull()
            ?: emptyMap()
        val modItemTags = parseItemTags(textContents)
        val recipes = parseRecipes(textContents)

        // Blocks take precedence over BlockItems so Bedrock doesn't get duplicate ID collisions.
        // Also exclude textures already claimed as sub-faces of a block model (e.g. *_top, *_side).
        val referencedBlockFacePaths = blockModelFaces.values.flatMap { it.values }.toSet()
        val standaloneBlockTextureIds = blockTextures.entries
            .filter { (id, path) -> id in blockModelFaces || path !in referencedBlockFacePaths }
            .map { it.key }
        val discoveredBlockIds = (standaloneBlockTextureIds + blockModelFaces.keys).toSortedSet()
        val discoveredItemIds = (itemTextures.keys + itemModelInfo.keys)
            .filterNot { it in discoveredBlockIds }
            .toSortedSet()

        val blockInfos = discoveredBlockIds.map { blockId ->
            val faces = blockModelFaces[blockId]?.takeIf { it.isNotEmpty() }
                ?: blockTextures[blockId]?.let { mapOf("*" to it) }
                ?: emptyMap()
            ParsedBlockInfo(
                id = blockId,
                displayName = resolveDisplayName(blockId, primaryNs, "block", mergedLang),
                faceTextures = faces,
                lootDropItem = blockLootDrops[blockId]
            )
        }

        val itemInfos = discoveredItemIds.map { itemId ->
            val (parent, _) = itemModelInfo[itemId] ?: (null to null)
            ParsedItemInfo(
                id = itemId,
                displayName = resolveDisplayName(itemId, primaryNs, "item", mergedLang),
                archetype = JavaToBedrockMapper.classifyItem(itemId, parent),
                textureEntryPath = itemTextures[itemId]
            )
        }

        val warnings = mutableListOf<String>()
        if (itemInfos.isEmpty() && blockInfos.isEmpty() && recipes.isEmpty()) {
            warnings.add("Tidak ada item, blok, atau resep standar yang terdeteksi di arsip ini.")
        }
        if (classScan.classCount > 0) {
            val hintsText = if (classScan.detectedHookHints.isNotEmpty()) {
                " (${classScan.detectedHookHints.joinToString(", ")})"
            } else {
                ""
            }
            warnings.add("Ditemukan ${classScan.classCount} file bytecode Java (.class)$hintsText. Script API @minecraft/server akan disiapkan sebagai kerangka awal.")
        }
        if (primaryNs == "minecraft") {
            warnings.add("Namespace 'minecraft' terdeteksi; disarankan mengganti namespace agar tidak bentrok dengan resource vanilla.")
        }

        return JavaModAnalysis(
            sourceFileName = originalFileName,
            sourceSizeBytes = jarFile.length(),
            cachedJarPath = jarFile.absolutePath,
            metadata = metadata,
            itemInfos = itemInfos,
            blockInfos = blockInfos,
            itemTextures = itemTextures,
            blockTextures = blockTextures,
            otherTextureCount = otherTextures,
            recipes = recipes,
            langEntries = mergedLang,
            langMapsByLocale = langMapsByLocale,
            modItemTags = modItemTags,
            soundFiles = soundFiles,
            lootTableCount = lootTableCount,
            classScan = classScan,
            modelCount = modelCount,
            warnings = warnings
        )
    }

    private fun buildTextureLookupMap(paths: List<String>): Map<String, String> {
        val map = hashMapOf<String, String>()
        for (path in paths) {
            // assets/<ns>/textures/<subpath>.png -> "<ns>:<subpath>"
            val parts = path.split("/")
            if (parts.size >= 4 && parts[0].equals("assets", true) && parts[2].equals("textures", true)) {
                val ns = parts[1].lowercase(Locale.ROOT)
                val rel = parts.drop(3).joinToString("/").substringBeforeLast('.').lowercase(Locale.ROOT)
                map["$ns:$rel"] = path
                // 1.12 compatibility: textures/items/ -> item/
                if (rel.startsWith("items/")) map["$ns:item/${rel.removePrefix("items/")}"] = path
                if (rel.startsWith("blocks/")) map["$ns:block/${rel.removePrefix("blocks/")}"] = path
            }
        }
        return map
    }

    private fun resolveTextureRef(
        rawRef: String,
        defaultNs: String,
        lookup: Map<String, String>
    ): String? {
        val cleaned = rawRef.trim().lowercase(Locale.ROOT)
        if (cleaned.isEmpty() || cleaned.startsWith("#")) return null
        val key = if (':' in cleaned) cleaned else "$defaultNs:$cleaned"
        return lookup[key]
    }

    private fun parseItemModel(content: String?): Pair<String?, String?> {
        if (content.isNullOrBlank()) return null to null
        val json = JsonCodec.parseObject(content) ?: return null to null
        val parent = json.str("parent")
        val textures = json.obj("textures")
        val layer0 = textures?.str("layer0") ?: textures?.str("all")
        return parent to layer0
    }

    private fun parseBlockModelFaces(
        content: String?,
        defaultNs: String,
        lookup: Map<String, String>
    ): Map<String, String> {
        if (content.isNullOrBlank()) return emptyMap()
        val json = JsonCodec.parseObject(content) ?: return emptyMap()
        val textures = json.obj("textures") ?: return emptyMap()

        val resolved = linkedMapOf<String, String>()
        val allTex = textures.str("all")?.let { resolveTextureRef(it, defaultNs, lookup) }
        if (allTex != null) {
            resolved["*"] = allTex
            return resolved
        }

        val endTex = textures.str("end")?.let { resolveTextureRef(it, defaultNs, lookup) }
        val topTex = textures.str("top")?.let { resolveTextureRef(it, defaultNs, lookup) } ?: endTex
        val bottomTex = textures.str("bottom")?.let { resolveTextureRef(it, defaultNs, lookup) } ?: endTex
        val sideTex = textures.str("side")?.let { resolveTextureRef(it, defaultNs, lookup) }

        val up = textures.str("up")?.let { resolveTextureRef(it, defaultNs, lookup) } ?: topTex
        val down = textures.str("down")?.let { resolveTextureRef(it, defaultNs, lookup) } ?: bottomTex
        val north = textures.str("north")?.let { resolveTextureRef(it, defaultNs, lookup) }
            ?: textures.str("front")?.let { resolveTextureRef(it, defaultNs, lookup) }
            ?: sideTex
        val south = textures.str("south")?.let { resolveTextureRef(it, defaultNs, lookup) } ?: sideTex
        val east = textures.str("east")?.let { resolveTextureRef(it, defaultNs, lookup) } ?: sideTex
        val west = textures.str("west")?.let { resolveTextureRef(it, defaultNs, lookup) } ?: sideTex

        up?.let { resolved["up"] = it }
        down?.let { resolved["down"] = it }
        north?.let { resolved["north"] = it }
        south?.let { resolved["south"] = it }
        east?.let { resolved["east"] = it }
        west?.let { resolved["west"] = it }

        if (resolved.isEmpty()) {
            val anyFirst = textures.values.filterIsInstance<String>()
                .firstNotNullOfOrNull { resolveTextureRef(it, defaultNs, lookup) }
            if (anyFirst != null) resolved["*"] = anyFirst
        }
        return resolved
    }

    private fun parseFirstLootDropItem(content: String): String? {
        val json = JsonCodec.parseObject(content) ?: return null
        val pools = json.arr("pools") ?: return null
        val firstPool = pools.firstOrNull() as? Map<*, *> ?: return null
        val entries = firstPool["entries"] as? List<*> ?: return null
        val firstEntry = entries.firstOrNull() as? Map<*, *> ?: return null
        return firstEntry["name"] as? String
    }

    private fun parseItemTags(texts: Map<String, String>): Map<String, List<String>> {
        val tags = linkedMapOf<String, List<String>>()
        for ((path, content) in texts) {
            val lower = path.lowercase(Locale.ROOT)
            if (!lower.startsWith("data/") || !lower.endsWith(".json")) continue
            if (!lower.contains("/tags/items/") && !lower.contains("/tags/item/")) continue
            val parts = lower.split("/")
            val ns = parts.getOrNull(1) ?: continue
            val tagSub = lower.substringAfter("/tags/items/", "").ifEmpty { lower.substringAfter("/tags/item/", "") }
                .substringBeforeLast('.')
            if (tagSub.isEmpty()) continue
            val json = JsonCodec.parseObject(content) ?: continue
            val values = json.arr("values")?.mapNotNull { entry ->
                when (entry) {
                    is String -> entry
                    is Map<*, *> -> entry["id"] as? String
                    else -> null
                }
            }.orEmpty()
            if (values.isNotEmpty()) {
                tags["$ns:$tagSub"] = values
            }
        }
        return tags
    }

    private fun detectNamespaces(entries: List<String>): List<String> {
        val counts = linkedMapOf<String, Int>()
        for (entry in entries) {
            val parts = entry.split("/")
            if (parts.size >= 3 && (parts[0] == "assets" || parts[0] == "data")) {
                val ns = sanitizeIdentifier(parts[1])
                if (ns.isNotEmpty() && ns != "minecraft" && ns != "forge" && ns != "c") {
                    counts[ns] = (counts[ns] ?: 0) + 1
                }
            }
        }
        return counts.entries.sortedByDescending { it.value }.map { it.key }
    }

    private fun parseMetadata(
        entryNames: List<String>,
        texts: Map<String, String>,
        namespaces: List<String>,
        fileName: String
    ): JavaModMetadata {
        val fallbackId = namespaces.firstOrNull()
            ?: sanitizeIdentifier(fileName.substringBeforeLast('.')).ifEmpty { "custom_mod" }

        val neoforgeToml = texts.entries.firstOrNull { it.key.equals("META-INF/neoforge.mods.toml", true) }?.value
        val forgeToml = texts.entries.firstOrNull { it.key.equals("META-INF/mods.toml", true) }?.value
        val tomlText = neoforgeToml ?: forgeToml
        if (tomlText != null) {
            val loader = if (neoforgeToml != null) ModLoader.NEOFORGE else ModLoader.FORGE
            val modId = extractTomlValue(tomlText, "modId")?.let(::sanitizeIdentifier)?.ifEmpty { null } ?: fallbackId
            val displayName = extractTomlValue(tomlText, "displayName") ?: prettifyId(modId)
            val version = extractTomlValue(tomlText, "version")?.takeUnless { it.contains("\${") } ?: "1.0.0"
            val authors = extractTomlValue(tomlText, "authors") ?: "Tidak diketahui"
            val description = extractTomlMultiLine(tomlText, "description")
                ?: "Addon hasil konversi dari mod $displayName."
            val logo = extractTomlValue(tomlText, "logoFile")?.let { logoName ->
                entryNames.firstOrNull { it.equals(logoName, true) || it.endsWith("/$logoName", true) }
            }
            return JavaModMetadata(
                modId = modId,
                displayName = displayName,
                version = version,
                description = description,
                authors = authors,
                loader = loader,
                iconEntryPath = logo ?: findFallbackIcon(entryNames)
            )
        }

        val fabricJson = texts.entries.firstOrNull { it.key.equals("fabric.mod.json", true) }?.value
        if (fabricJson != null) {
            val obj = JsonCodec.parseObject(fabricJson)
            if (obj != null) {
                val modId = sanitizeIdentifier(obj.str("id") ?: fallbackId).ifEmpty { fallbackId }
                val name = obj.str("name")?.ifBlank { null } ?: prettifyId(modId)
                val version = obj.str("version")?.ifBlank { null } ?: "1.0.0"
                val description = obj.str("description") ?: "Addon hasil konversi dari Fabric mod $name."
                val authors = obj.arr("authors")?.mapNotNull { item ->
                    when (item) {
                        is Map<*, *> -> item["name"] as? String
                        is String -> item
                        else -> null
                    }
                }?.filter { it.isNotBlank() }?.joinToString(", ")?.ifBlank { null } ?: "Tidak diketahui"
                val iconPath = obj.str("icon")?.takeIf { it.isNotBlank() }?.let { icon ->
                    entryNames.firstOrNull { it.equals(icon, true) || it.endsWith("/$icon", true) }
                }
                return JavaModMetadata(
                    modId = modId,
                    displayName = name,
                    version = version,
                    description = description,
                    authors = authors,
                    loader = ModLoader.FABRIC,
                    iconEntryPath = iconPath ?: findFallbackIcon(entryNames)
                )
            }
        }

        val mcmodInfo = texts.entries.firstOrNull { it.key.equals("mcmod.info", true) }?.value
        if (mcmodInfo != null) {
            val parsedAny = JsonCodec.parseAny(mcmodInfo)
            @Suppress("UNCHECKED_CAST")
            val modList = when (parsedAny) {
                is List<*> -> parsedAny
                is Map<*, *> -> parsedAny["modList"] as? List<*>
                else -> null
            }
            @Suppress("UNCHECKED_CAST")
            val firstObj = modList?.firstOrNull() as? Map<String, Any?>
            if (firstObj != null) {
                val modId = sanitizeIdentifier(firstObj.str("modid") ?: fallbackId).ifEmpty { fallbackId }
                val name = firstObj.str("name") ?: prettifyId(modId)
                val version = firstObj.str("version") ?: "1.0.0"
                val desc = firstObj.str("description") ?: "Addon hasil konversi dari $name."
                val authors = firstObj.arr("authorList")?.filterIsInstance<String>()
                    ?.filter { it.isNotBlank() }?.joinToString(", ")?.ifBlank { null } ?: "Tidak diketahui"
                val logo = firstObj.str("logoFile")?.takeIf { it.isNotBlank() }?.let { logo ->
                    entryNames.firstOrNull { it.equals(logo, true) || it.endsWith("/$logo", true) }
                }
                return JavaModMetadata(
                    modId = modId,
                    displayName = name,
                    version = version,
                    description = desc,
                    authors = authors,
                    loader = ModLoader.LEGACY_FORGE,
                    iconEntryPath = logo ?: findFallbackIcon(entryNames)
                )
            }
        }

        return JavaModMetadata(
            modId = fallbackId,
            displayName = prettifyId(fallbackId),
            version = "1.0.0",
            description = "Addon Bedrock hasil konversi dari $fileName.",
            authors = "Komunitas",
            loader = ModLoader.UNKNOWN,
            iconEntryPath = findFallbackIcon(entryNames)
        )
    }

    private fun findFallbackIcon(entryNames: List<String>): String? {
        return entryNames.firstOrNull {
            val lower = it.lowercase(Locale.ROOT)
            lower.endsWith("icon.png") || lower.endsWith("logo.png")
        } ?: entryNames.firstOrNull {
            val lower = it.lowercase(Locale.ROOT)
            lower.contains("/textures/item/") && lower.endsWith(".png")
        }
    }

    private fun parseLangMapsByLocale(texts: Map<String, String>): Map<String, Map<String, String>> {
        val locales = linkedMapOf<String, LinkedHashMap<String, String>>()
        for ((path, content) in texts) {
            val lower = path.lowercase(Locale.ROOT)
            if (!lower.contains("/lang/")) continue
            val fileName = lower.substringAfterLast('/')
            if (fileName.endsWith(".json")) {
                val localeKey = fileName.removeSuffix(".json")
                val json = JsonCodec.parseObject(content) ?: continue
                val map = locales.getOrPut(localeKey) { linkedMapOf() }
                for ((k, v) in json) {
                    if (v is String && v.isNotBlank()) map[k] = v
                }
            } else if (fileName.endsWith(".lang")) {
                val localeKey = fileName.removeSuffix(".lang")
                val map = locales.getOrPut(localeKey) { linkedMapOf() }
                content.lineSequence().forEach { rawLine ->
                    val line = rawLine.trim()
                    if (line.isNotEmpty() && !line.startsWith("#") && '=' in line) {
                        val idx = line.indexOf('=')
                        val k = line.substring(0, idx).trim()
                        val v = line.substring(idx + 1).trim()
                        if (k.isNotEmpty() && v.isNotEmpty()) map[k] = v
                    }
                }
            }
        }
        return locales
    }

    private fun parseRecipes(texts: Map<String, String>): List<JavaRecipe> {
        val recipes = mutableListOf<JavaRecipe>()
        for ((path, content) in texts) {
            val lower = path.lowercase(Locale.ROOT)
            if (!lower.startsWith("data/") || !lower.endsWith(".json")) continue
            if (!lower.contains("/recipes/") && !lower.contains("/recipe/")) continue

            val recipeId = sanitizeIdentifier(path.substringAfterLast('/').substringBeforeLast('.'))
                .ifEmpty { "recipe_${recipes.size + 1}" }

            val json = JsonCodec.parseObject(content) ?: continue
            val rawType = (json.str("type") ?: "").lowercase(Locale.ROOT)
            val recipeType = when {
                rawType.endsWith("crafting_shaped") -> RecipeType.SHAPED
                rawType.endsWith("crafting_shapeless") -> RecipeType.SHAPELESS
                rawType.endsWith("smelting") -> RecipeType.SMELTING
                rawType.endsWith("blasting") -> RecipeType.BLASTING
                rawType.endsWith("smoking") -> RecipeType.SMOKING
                rawType.endsWith("stonecutting") -> RecipeType.STONECUTTING
                else -> RecipeType.UNSUPPORTED
            }

            val (resultItem, resultCount) = extractResult(json)

            when (recipeType) {
                RecipeType.SHAPED -> {
                    val pattern = json.arr("pattern")?.filterIsInstance<String>().orEmpty()
                    val keyObj = json.obj("key")
                    val keyMap = linkedMapOf<String, RecipeIngredient>()
                    if (keyObj != null) {
                        for ((sym, valAny) in keyObj) {
                            val ing = extractIngredient(valAny)
                            if (ing != null) keyMap[sym] = ing
                        }
                    }
                    recipes.add(
                        JavaRecipe(
                            id = recipeId,
                            type = recipeType,
                            pattern = pattern,
                            keys = keyMap,
                            resultItem = resultItem,
                            resultCount = resultCount,
                            rawJson = content
                        )
                    )
                }

                RecipeType.SHAPELESS -> {
                    val ingredients = json.arr("ingredients")?.mapNotNull { extractIngredient(it) }.orEmpty()
                    recipes.add(
                        JavaRecipe(
                            id = recipeId,
                            type = recipeType,
                            ingredients = ingredients,
                            resultItem = resultItem,
                            resultCount = resultCount,
                            rawJson = content
                        )
                    )
                }

                RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING, RecipeType.STONECUTTING -> {
                    val ing = extractIngredient(json["ingredient"])
                    recipes.add(
                        JavaRecipe(
                            id = recipeId,
                            type = recipeType,
                            ingredients = if (ing != null) listOf(ing) else emptyList(),
                            resultItem = resultItem,
                            resultCount = resultCount,
                            rawJson = content
                        )
                    )
                }

                RecipeType.UNSUPPORTED -> {
                    recipes.add(
                        JavaRecipe(
                            id = recipeId,
                            type = RecipeType.UNSUPPORTED,
                            resultItem = resultItem,
                            resultCount = resultCount,
                            rawJson = content
                        )
                    )
                }
            }
        }
        return recipes.sortedBy { it.id }
    }

    private fun extractResult(json: Map<String, Any?>): Pair<String, Int> {
        val resultVal = json["result"]
        return when (resultVal) {
            is Map<*, *> -> {
                val id = (resultVal["id"] as? String)?.ifBlank { null }
                    ?: (resultVal["item"] as? String).orEmpty()
                val count = (resultVal["count"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
                id to count
            }
            is String -> resultVal to ((json["count"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1)
            else -> "" to 1
        }
    }

    private fun extractIngredient(raw: Any?): RecipeIngredient? {
        return when (raw) {
            is String -> {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) null
                else RecipeIngredient(trimmed.removePrefix("#"), isTag = trimmed.startsWith("#"))
            }
            is Map<*, *> -> {
                val item = raw["item"] as? String
                val id = raw["id"] as? String
                val tag = raw["tag"] as? String
                when {
                    !item.isNullOrBlank() -> RecipeIngredient(item, isTag = false)
                    !id.isNullOrBlank() -> RecipeIngredient(id, isTag = false)
                    !tag.isNullOrBlank() -> RecipeIngredient(tag, isTag = true)
                    else -> null
                }
            }
            is List<*> -> raw.firstOrNull()?.let { extractIngredient(it) }
            else -> null
        }
    }

    private fun resolveDisplayName(
        id: String,
        oldNamespace: String,
        prefix: String,
        langMap: Map<String, String>
    ): String {
        val candidates = listOf(
            "$prefix.$oldNamespace.$id",
            "tile.$oldNamespace.$id.name",
            "item.$oldNamespace.$id.name"
        )
        for (candidate in candidates) {
            langMap[candidate]?.let { if (it.isNotBlank()) return it }
        }
        return prettifyId(id)
    }

    private fun extractTomlValue(toml: String, key: String): String? {
        val regex = Regex("""(?m)^\s*${Regex.escape(key)}\s*=\s*["']([^"'\r\n]+)["']""")
        return regex.find(toml)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractTomlMultiLine(toml: String, key: String): String? {
        val tripleRegex = Regex("""(?s)^\s*${Regex.escape(key)}\s*=\s*'''(.*?)'''""")
        val tripleDouble = Regex("""(?s)^\s*${Regex.escape(key)}\s*=\s*\"\"\"(.*?)\"\"\"""")
        return (tripleRegex.find(toml) ?: tripleDouble.find(toml))?.groupValues?.getOrNull(1)?.trim()
            ?: extractTomlValue(toml, key)
    }

    companion object {
        fun sanitizeZipPath(rawPath: String): String? {
            val normalized = rawPath.replace('\\', '/').trimStart('/')
            if (normalized.isBlank() || normalized.contains("..")) return null
            return normalized
        }

        fun sanitizeIdentifier(raw: String): String {
            return raw.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9_]"), "_")
                .trim('_')
        }

        fun prettifyId(id: String): String {
            return id.split('_')
                .filter { it.isNotBlank() }
                .joinToString(" ") { part ->
                    part.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                    }
                }
                .ifBlank { "Custom Pack" }
        }
    }
}
