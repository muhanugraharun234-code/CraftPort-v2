package com.example.ai

import android.util.Log
import com.example.engine.JsonCodec
import com.example.engine.arr
import com.example.engine.num
import com.example.engine.str
import com.example.model.AiModelOption
import com.example.model.ConversionConfig
import com.example.model.JavaModAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "ProDevAiPorter"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiItemTuning(
    val id: String,
    val damage: Int?,
    val maxDurability: Int?,
    val nutrition: Int?,
    val effectHint: String?
)

data class AiBlockTuning(
    val id: String,
    val lightEmission: Int?,
    val secondsToDestroy: Double?,
    val explosionResistance: Double?
)

data class AiEntitySkeleton(
    val id: String,
    val displayName: String,
    val health: Int,
    val movementSpeed: Double,
    val attackDamage: Int
)

data class AiPortingPlan(
    val scriptApiJs: String,
    val itemTunings: List<AiItemTuning>,
    val blockTunings: List<AiBlockTuning>,
    val entitySkeletons: List<AiEntitySkeleton>,
    val architectNotes: List<String>
)

class ProDevAiPorter {

    private val portingPlanSchema = Schema.obj(
        properties = mapOf(
            "scriptApiJs" to Schema.string(
                description = "Complete, valid ES module JavaScript code for BP/scripts/main.js using @minecraft/server 1.14.0 APIs (world.afterEvents, system.run, itemUse, playerBreakBlock, entityHitEntity) implementing custom behaviors matching the Java mod."
            ),
            "itemTunings" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Item identifier without namespace"),
                        "damage" to Schema.integer(description = "Attack damage value if weapon/tool", nullable = true),
                        "maxDurability" to Schema.integer(description = "Max durability if tool/armor", nullable = true),
                        "nutrition" to Schema.integer(description = "Nutrition if food item", nullable = true),
                        "effectHint" to Schema.string(description = "Optional Bedrock status effect hint", nullable = true)
                    ),
                    optionalProperties = listOf("damage", "maxDurability", "nutrition", "effectHint")
                ),
                description = "Per-item Bedrock component tuning inferred from item names and mod context."
            ),
            "blockTunings" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Block identifier without namespace"),
                        "lightEmission" to Schema.integer(description = "Light level 0-15 if glowing/forge/charged block", nullable = true),
                        "secondsToDestroy" to Schema.double(description = "Mining seconds", nullable = true),
                        "explosionResistance" to Schema.double(description = "Explosion resistance", nullable = true)
                    ),
                    optionalProperties = listOf("lightEmission", "secondsToDestroy", "explosionResistance")
                ),
                description = "Per-block Bedrock physics & lighting tuning."
            ),
            "entitySkeletons" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Snake_case entity ID"),
                        "displayName" to Schema.string(description = "Human-readable name"),
                        "health" to Schema.integer(description = "Max health"),
                        "movementSpeed" to Schema.double(description = "Movement speed e.g. 0.25"),
                        "attackDamage" to Schema.integer(description = "Melee attack damage, 0 if passive")
                    )
                ),
                description = "Bedrock entity stats for any custom mob/entity detected in the mod."
            ),
            "architectNotes" to Schema.array(
                items = Schema.string(),
                description = "Concise Indonesian engineering notes summarizing how the Java mod mechanics were ported to Bedrock."
            )
        ),
        optionalProperties = listOf("entitySkeletons")
    )

    private val systemPrompt = content {
        text(
            "You are a principal Minecraft Bedrock Edition Addon Engineer & Java Forge/Fabric reverse-engineering specialist. " +
                "You port Minecraft Java mod mechanics into clean, crash-free Minecraft Bedrock Behavior Pack JSON and @minecraft/server Script API JavaScript. " +
                "Always write valid @minecraft/server v1.14.0 code using proper imports (`import { world, system } from \"@minecraft/server\";`), guard against undefined entities/items, and use exact namespace prefixes."
        )
    }

    private val structuredModelCache = mutableMapOf<AiModelOption, GenerativeModel>()
    private val codeModelCache = mutableMapOf<AiModelOption, GenerativeModel>()

    private fun thinkingLevelFor(option: AiModelOption): ThinkingLevel = when (option) {
        AiModelOption.GEMINI_4_HYDROGEN -> ThinkingLevel.LOW
        AiModelOption.GEMINI_3_8_FLASH -> ThinkingLevel.LOW
        AiModelOption.GEMINI_3_5_FLASH_LITE -> ThinkingLevel.MINIMAL
        AiModelOption.GEMINI_4_ARGON -> ThinkingLevel.LOW
    }

    private fun fallbackOptionFor(option: AiModelOption): AiModelOption = when (option) {
        AiModelOption.GEMINI_3_5_FLASH_LITE -> AiModelOption.GEMINI_4_HYDROGEN
        else -> AiModelOption.GEMINI_3_5_FLASH_LITE
    }

    private fun structuredConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = portingPlanSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun getStructuredModel(option: AiModelOption): GenerativeModel =
        synchronized(structuredModelCache) {
            structuredModelCache.getOrPut(option) {
                Firebase.ai.generativeModel(
                    modelName = option.modelId,
                    generationConfig = structuredConfig(thinkingLevelFor(option)),
                    systemInstruction = systemPrompt
                )
            }
        }

    private fun codeGenConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun getCodeModel(option: AiModelOption): GenerativeModel =
        synchronized(codeModelCache) {
            codeModelCache.getOrPut(option) {
                Firebase.ai.generativeModel(
                    modelName = option.modelId,
                    generationConfig = codeGenConfig(thinkingLevelFor(option)),
                    systemInstruction = systemPrompt
                )
            }
        }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateProDevPortingPlan(
        analysis: JavaModAnalysis,
        config: ConversionConfig,
        onProgressText: (String) -> Unit
    ): AiPortingPlan {
        val ns = config.namespace.ifBlank { analysis.metadata.modId }
        val itemsSummary = analysis.itemInfos.take(25).joinToString("\n") {
            "- $ns:${it.id} (${it.displayName}, archetype=${it.archetype.name})"
        }.ifBlank { "(tidak ada item)" }

        val blocksSummary = analysis.blockInfos.take(25).joinToString("\n") {
            "- $ns:${it.id} (${it.displayName})"
        }.ifBlank { "(tidak ada blok)" }

        val entitiesSummary = analysis.classScan.discoveredEntityIds.joinToString(", ")
            .ifBlank { "tidak terdeteksi" }

        val hookHints = analysis.classScan.detectedHookHints.joinToString(", ")
            .ifBlank { "standard item/block interactions" }

        val prompt = """
            Port mod Java berikut menjadi implementasi Minecraft Bedrock Addon profesional (target Bedrock ${config.targetBedrockVersion}, namespace "$ns"):
            Nama Mod: ${analysis.metadata.displayName} (v${analysis.metadata.version})
            Loader: ${analysis.metadata.loader.displayLabel}
            Deskripsi: ${analysis.metadata.description}
            Jumlah file .class: ${analysis.javaClassCount}
            Sinyal Bytecode (.class): $hookHints
            Entitas terdeteksi: $entitiesSummary

            Daftar Item:
            $itemsSummary

            Daftar Blok:
            $blocksSummary

            Instruksi teknis:
            1. Tulis `scriptApiJs` lengkap dan siap jalan untuk `BP/scripts/main.js` memakai `@minecraft/server` (versi 1.14.0):
               - Tangani `world.afterEvents.itemUse` / `world.afterEvents.entityHitEntity` / `world.afterEvents.playerBreakBlock` / `world.afterEvents.itemCompleteUse` untuk item, senjata, alat, makanan, dan blok mod di atas dengan efek gameplay nyata (misal partikel/suara, efek status `addEffect`, kecepatan gali/bonus drop, atau aksi blok khusus).
               - Gunakan identifier persis dengan namespace `$ns:`.
            2. Isi `itemTunings` dan `blockTunings` secara proporsional sesuai nama & fungsi item/blok (misal blok "ore", "forge", "charged", "glow" diberi `lightEmission` 7-12 dan ketahanan wajar).
            3. Jika ada entitas terdeteksi, isi `entitySkeletons` dengan statistik seimbang.
            4. Tulis `architectNotes` dalam bahasa Indonesia singkat yang menjelaskan hasil porting profesional yang dibuat AI.
        """.trimIndent()

        val selectedModel = config.aiModelOption
        val fallbackModel = fallbackOptionFor(selectedModel)
        val rawJson = runWithFallback(
            primary = getStructuredModel(selectedModel),
            fallback = getStructuredModel(fallbackModel)
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onProgressText("${selectedModel.displayName} menulis kode (${buffer.length} karakter)...")
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Model AI mengembalikan respons JSON kosong.")
        }

        val parsed = JsonCodec.parseObject(rawJson)
            ?: throw IllegalStateException("Respons JSON dari AI tidak dapat di-parse.")

        val scriptApiJs = parsed.str("scriptApiJs").orEmpty().ifBlank {
            throw IllegalStateException("Kode Script API dari AI kosong.")
        }

        val itemTunings = parsed.arr("itemTunings")?.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val id = (obj["id"] as? String)?.substringAfter(':')?.trim().orEmpty()
            if (id.isEmpty()) return@mapNotNull null
            AiItemTuning(
                id = id,
                damage = (obj["damage"] as? Number)?.toInt(),
                maxDurability = (obj["maxDurability"] as? Number)?.toInt(),
                nutrition = (obj["nutrition"] as? Number)?.toInt(),
                effectHint = obj["effectHint"] as? String
            )
        }.orEmpty()

        val blockTunings = parsed.arr("blockTunings")?.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val id = (obj["id"] as? String)?.substringAfter(':')?.trim().orEmpty()
            if (id.isEmpty()) return@mapNotNull null
            AiBlockTuning(
                id = id,
                lightEmission = (obj["lightEmission"] as? Number)?.toInt(),
                secondsToDestroy = (obj["secondsToDestroy"] as? Number)?.toDouble(),
                explosionResistance = (obj["explosionResistance"] as? Number)?.toDouble()
            )
        }.orEmpty()

        val entitySkeletons = parsed.arr("entitySkeletons")?.mapNotNull { entry ->
            val obj = entry as? Map<*, *> ?: return@mapNotNull null
            val id = (obj["id"] as? String)?.substringAfter(':')?.trim().orEmpty()
            if (id.isEmpty()) return@mapNotNull null
            AiEntitySkeleton(
                id = id,
                displayName = obj["displayName"] as? String ?: id,
                health = (obj["health"] as? Number)?.toInt() ?: 20,
                movementSpeed = (obj["movementSpeed"] as? Number)?.toDouble() ?: 0.25,
                attackDamage = (obj["attackDamage"] as? Number)?.toInt() ?: 3
            )
        }.orEmpty()

        val architectNotes = parsed.arr("architectNotes")?.filterIsInstance<String>().orEmpty()

        return AiPortingPlan(
            scriptApiJs = scriptApiJs,
            itemTunings = itemTunings,
            blockTunings = blockTunings,
            entitySkeletons = entitySkeletons,
            architectNotes = architectNotes
        )
    }

    suspend fun refineFileWithAiStream(
        filePath: String,
        currentContent: String,
        userInstruction: String,
        namespace: String,
        modelOption: AiModelOption = AiModelOption.GEMINI_4_HYDROGEN,
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Kamu adalah Developer Senior Minecraft Bedrock Addon.
            Perbarui file berikut sesuai permintaan user dan pastikan sintaksnya 100% valid untuk Minecraft Bedrock (namespace: "$namespace").
            PENTING: Kembalikan HANYA isi file final yang sudah diperbarui (tanpa pembuka/penutup percakapan, tanpa markdown ```).

            Path file: $filePath
            Permintaan user: $userInstruction

            Isi file saat ini:
            $currentContent
        """.trimIndent()

        val fallbackModel = fallbackOptionFor(modelOption)
        val result = runWithFallback(
            primary = getCodeModel(modelOption),
            fallback = getCodeModel(fallbackModel)
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (result.isBlank()) {
            throw IllegalStateException("AI tidak menghasilkan kode pembaruan.")
        }
        return result.trim()
    }
}
