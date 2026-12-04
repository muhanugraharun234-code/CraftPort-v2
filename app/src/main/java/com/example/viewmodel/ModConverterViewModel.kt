package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ProDevAiPorter
import com.example.billing.ProBillingManager
import com.example.billing.ProEntitlementState
import com.example.billing.ProPlanOffer
import com.example.data.AppThemeMode
import com.example.data.ConverterPreferences
import com.example.data.UserConverterDefaults
import com.example.engine.BedrockAddonBuilder
import com.example.engine.JavaModParser
import com.example.engine.SampleModGenerator
import com.example.model.AddonArchiveEntry
import com.example.model.AiModelOption
import com.example.model.ConversionConfig
import com.example.model.ConversionResult
import com.example.model.JavaModAnalysis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val TAG = "ModConverterViewModel"

enum class ConversionStage {
    IDLE,
    PARSING_JAR,
    MAPPING_ASSETS,
    AI_PORTING,
    PACKAGING_MCADDON,
    COMPLETED,
    FAILED
}

data class ModConverterUiState(
    val isAnalyzing: Boolean = false,
    val isConverting: Boolean = false,
    val convertingStatus: String? = null,
    val conversionProgress: Float = 0f,
    val conversionStage: ConversionStage = ConversionStage.IDLE,
    val showStatusScreen: Boolean = false,
    val analysis: JavaModAnalysis? = null,
    val config: ConversionConfig = ConversionConfig(packName = "", namespace = ""),
    val latestResult: ConversionResult? = null,
    val history: List<ConversionResult> = emptyList(),
    val inspectedResult: ConversionResult? = null,
    val selectedEntry: AddonArchiveEntry? = null,
    val selectedEntryContent: String? = null,
    val isRefiningEntry: Boolean = false,
    val refinerStreamText: String? = null,
    val refinerError: String? = null,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val refinerModelOption: AiModelOption = AiModelOption.GEMINI_4_HYDROGEN,
    val proEntitlement: ProEntitlementState = ProEntitlementState(),
    val showProPaywallSheet: Boolean = false
)

class ModConverterViewModel(application: Application) : AndroidViewModel(application) {

    private val parser = JavaModParser()
    private val builder = BedrockAddonBuilder()
    private val prefs = ConverterPreferences(application.applicationContext)
    private val aiPorter by lazy { ProDevAiPorter() }
    private val billingManager by lazy { ProBillingManager(application.applicationContext) }

    private val outputDir = File(application.filesDir, "converted_addons")
    private val importedCacheDir = File(application.cacheDir, "imported_mods")

    private val _uiState = MutableStateFlow(ModConverterUiState())
    val uiState: StateFlow<ModConverterUiState> = _uiState.asStateFlow()

    init {
        observeThemeMode()
        observeBillingEntitlement()
        loadInitialData()
    }

    private fun observeBillingEntitlement() {
        viewModelScope.launch {
            billingManager.entitlementState.collect { entitlement ->
                _uiState.update { state ->
                    val fallbackToFree = !entitlement.isProUnlocked && state.config.aiModelOption.isPaid
                    val nextConfig = if (fallbackToFree) {
                        state.config.copy(aiModelOption = AiModelOption.GEMINI_4_HYDROGEN)
                    } else {
                        state.config
                    }
                    val nextRefiner = if (!entitlement.isProUnlocked && state.refinerModelOption.isPaid) {
                        AiModelOption.GEMINI_4_HYDROGEN
                    } else {
                        state.refinerModelOption
                    }
                    state.copy(
                        proEntitlement = entitlement,
                        config = nextConfig,
                        refinerModelOption = nextRefiner
                    )
                }
            }
        }
    }

    private fun observeThemeMode() {
        viewModelScope.launch {
            prefs.themeModeFlow.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch {
            prefs.saveThemeMode(mode)
        }
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val savedDefaults = prefs.defaultsFlow.first()
            val savedHistory = withContext(Dispatchers.IO) {
                builder.loadSavedConversions(outputDir)
            }
            val parsedModel = AiModelOption.fromModelId(savedDefaults.selectedAiModelId)
            val savedAiModel = if (parsedModel.isPaid && !_uiState.value.proEntitlement.isProUnlocked) {
                AiModelOption.GEMINI_4_HYDROGEN
            } else {
                parsedModel
            }
            _uiState.update { state ->
                state.copy(
                    history = savedHistory,
                    refinerModelOption = savedAiModel,
                    config = state.config.copy(
                        targetBedrockVersion = savedDefaults.targetBedrockVersion,
                        convertItems = savedDefaults.convertItems,
                        convertBlocks = savedDefaults.convertBlocks,
                        convertRecipes = savedDefaults.convertRecipes,
                        convertTextures = savedDefaults.convertTextures,
                        convertLang = savedDefaults.convertLang,
                        convertSounds = savedDefaults.convertSounds,
                        includeScriptApi = savedDefaults.includeScriptApi,
                        cropAnimatedTextures = savedDefaults.cropAnimatedTextures,
                        useAiProDevPorting = savedDefaults.useAiProDevPorting,
                        aiModelOption = savedAiModel
                    )
                )
            }
        }
    }

    fun importJarFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isAnalyzing = true, errorMessage = null, latestResult = null)
            }
            runCatching {
                val context = getApplication<Application>()
                val displayName = resolveFileName(uri) ?: "mod_import.jar"
                if (!displayName.endsWith(".jar", true) && !displayName.endsWith(".zip", true)) {
                    throw IllegalArgumentException("Pilih file berformat .jar atau .zip mod Minecraft Java.")
                }

                val tempFile = withContext(Dispatchers.IO) {
                    if (!importedCacheDir.exists()) importedCacheDir.mkdirs()
                    val dest = File(importedCacheDir, "active_mod_${System.currentTimeMillis()}.jar")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(dest).use { output ->
                            input.copyTo(output)
                        }
                    } ?: throw IllegalStateException("Tidak dapat membuka file yang dipilih.")
                    dest
                }

                withContext(Dispatchers.IO) {
                    parser.parseJar(tempFile, displayName)
                }
            }.onSuccess { analysis ->
                applyAnalysis(analysis)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = err.message ?: "Gagal membaca arsip .jar."
                    )
                }
            }
        }
    }

    fun loadSampleMod() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isAnalyzing = true, errorMessage = null, latestResult = null)
            }
            runCatching {
                val context = getApplication<Application>()
                val sampleFile = withContext(Dispatchers.IO) {
                    SampleModGenerator.createSampleJavaMod(context.cacheDir)
                }
                withContext(Dispatchers.IO) {
                    parser.parseJar(sampleFile, sampleFile.name)
                }
            }.onSuccess { analysis ->
                applyAnalysis(analysis)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = err.message ?: "Gagal memuat mod sampel."
                    )
                }
            }
        }
    }

    private suspend fun applyAnalysis(analysis: JavaModAnalysis) {
        val defaults = prefs.defaultsFlow.first()
        _uiState.update { state ->
            state.copy(
                isAnalyzing = false,
                analysis = analysis,
                latestResult = null,
                errorMessage = null,
                conversionStage = ConversionStage.PARSING_JAR,
                conversionProgress = 0.25f,
                convertingStatus = "Arsip .jar selesai dianalisis dan siap dikonversi.",
                config = ConversionConfig(
                    packName = analysis.metadata.displayName,
                    namespace = analysis.metadata.modId,
                    packVersion = normalizeVersion(analysis.metadata.version),
                    targetBedrockVersion = defaults.targetBedrockVersion,
                    convertItems = defaults.convertItems,
                    convertBlocks = defaults.convertBlocks,
                    convertRecipes = defaults.convertRecipes,
                    convertTextures = defaults.convertTextures,
                    convertLang = defaults.convertLang,
                    convertSounds = defaults.convertSounds,
                    includeScriptApi = defaults.includeScriptApi,
                    cropAnimatedTextures = defaults.cropAnimatedTextures,
                    useAiProDevPorting = defaults.useAiProDevPorting,
                    aiModelOption = AiModelOption.fromModelId(defaults.selectedAiModelId).let {
                        if (it.isPaid && !state.proEntitlement.isProUnlocked) AiModelOption.GEMINI_4_HYDROGEN else it
                    }
                )
            )
        }
    }

    fun updateConfig(transform: (ConversionConfig) -> ConversionConfig) {
        _uiState.update { state ->
            val updated = transform(state.config)
            if (updated.aiModelOption.isPaid && !state.proEntitlement.isProUnlocked) {
                state.copy(
                    config = updated.copy(aiModelOption = state.config.aiModelOption),
                    showProPaywallSheet = true
                )
            } else {
                state.copy(
                    config = updated,
                    refinerModelOption = updated.aiModelOption
                )
            }
        }
    }

    fun setRefinerModel(option: AiModelOption) {
        if (option.isPaid && !_uiState.value.proEntitlement.isProUnlocked) {
            _uiState.update { it.copy(showProPaywallSheet = true) }
            return
        }
        _uiState.update { it.copy(refinerModelOption = option) }
    }

    fun openProPaywall() {
        _uiState.update { it.copy(showProPaywallSheet = true) }
        billingManager.connectToPlayBilling()
    }

    fun closeProPaywall() {
        _uiState.update { it.copy(showProPaywallSheet = false) }
    }

    fun launchProPurchase(activity: Activity?, offer: ProPlanOffer) {
        if (activity == null) {
            _uiState.update { it.copy(errorMessage = "Tidak dapat membuka pembayaran Google Play dari konteks ini.") }
            return
        }
        val error = billingManager.launchPurchaseFlow(activity, offer)
        if (error != null) {
            _uiState.update { it.copy(toastMessage = error) }
        }
    }

    fun refreshProEntitlements() {
        billingManager.refreshEntitlements()
    }

    fun switchToFreeAiModelAndRetry() {
        _uiState.update { state ->
            state.copy(
                config = state.config.copy(
                    useAiProDevPorting = true,
                    aiModelOption = AiModelOption.GEMINI_4_HYDROGEN
                ),
                refinerModelOption = AiModelOption.GEMINI_4_HYDROGEN
            )
        }
        startConversion(forceOfflineWithoutAi = false)
    }

    fun openStatusScreen() {
        _uiState.update { it.copy(showStatusScreen = true) }
    }

    fun closeStatusScreen() {
        _uiState.update { it.copy(showStatusScreen = false) }
    }

    fun startConversion(forceOfflineWithoutAi: Boolean = false) {
        val currentAnalysis = _uiState.value.analysis ?: return
        val currentConfig = if (forceOfflineWithoutAi) {
            _uiState.value.config.copy(useAiProDevPorting = false)
        } else {
            _uiState.value.config
        }
        if (currentConfig.useAiProDevPorting &&
            currentConfig.aiModelOption.isPaid &&
            !_uiState.value.proEntitlement.isProUnlocked
        ) {
            _uiState.update {
                it.copy(
                    showProPaywallSheet = true,
                    toastMessage = "Buka paket ModForge Pro untuk memakai Gemini 4 Argon."
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    config = currentConfig,
                    isConverting = true,
                    showStatusScreen = true,
                    conversionStage = ConversionStage.MAPPING_ASSETS,
                    conversionProgress = 0.35f,
                    convertingStatus = "Memetakan item, blok, resep, dan tekstur...",
                    errorMessage = null
                )
            }

            prefs.saveDefaults(
                UserConverterDefaults(
                    targetBedrockVersion = currentConfig.targetBedrockVersion,
                    convertItems = currentConfig.convertItems,
                    convertBlocks = currentConfig.convertBlocks,
                    convertRecipes = currentConfig.convertRecipes,
                    convertTextures = currentConfig.convertTextures,
                    convertLang = currentConfig.convertLang,
                    convertSounds = currentConfig.convertSounds,
                    includeScriptApi = currentConfig.includeScriptApi,
                    cropAnimatedTextures = currentConfig.cropAnimatedTextures,
                    useAiProDevPorting = currentConfig.useAiProDevPorting,
                    selectedAiModelId = currentConfig.aiModelOption.modelId
                )
            )

            try {
                val aiPlan = if (currentConfig.useAiProDevPorting) {
                    _uiState.update {
                        it.copy(
                            conversionStage = ConversionStage.AI_PORTING,
                            conversionProgress = 0.50f,
                            convertingStatus = "${currentConfig.aiModelOption.displayName} (${currentConfig.aiModelOption.tierBadge}) menganalisis mod..."
                        )
                    }
                    var streamChars = 0
                    aiPorter.generateProDevPortingPlan(
                        analysis = currentAnalysis,
                        config = currentConfig,
                        onProgressText = { status ->
                            streamChars += 120
                            val dynamicProgress = (0.50f + (streamChars / 6000f).coerceAtMost(0.30f))
                            _uiState.update {
                                it.copy(
                                    conversionProgress = dynamicProgress,
                                    convertingStatus = status
                                )
                            }
                        }
                    )
                } else {
                    null
                }

                _uiState.update {
                    it.copy(
                        conversionStage = ConversionStage.PACKAGING_MCADDON,
                        conversionProgress = 0.85f,
                        convertingStatus = "Mengemas Behavior & Resource Pack (.mcaddon)..."
                    )
                }

                val result = withContext(Dispatchers.IO) {
                    builder.buildMcaddon(
                        analysis = currentAnalysis,
                        config = currentConfig,
                        outputDir = outputDir,
                        aiPlan = aiPlan
                    )
                }
                val refreshedHistory = withContext(Dispatchers.IO) {
                    builder.loadSavedConversions(outputDir)
                }
                _uiState.update {
                    it.copy(
                        isConverting = false,
                        conversionStage = ConversionStage.COMPLETED,
                        conversionProgress = 1.0f,
                        convertingStatus = "Konversi selesai! Paket siap dipasang.",
                        latestResult = result,
                        history = refreshedHistory,
                        toastMessage = "Berhasil membuat ${result.outputFileName}"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI porting timed out", e)
                _uiState.update {
                    it.copy(
                        isConverting = false,
                        conversionStage = ConversionStage.FAILED,
                        convertingStatus = "Porting AI melebihi batas waktu.",
                        errorMessage = "Porting AI melebihi batas waktu. Silakan coba lagi atau matikan Mode AI Pro-Dev."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Conversion / AI porting failed", e)
                _uiState.update {
                    it.copy(
                        isConverting = false,
                        conversionStage = ConversionStage.FAILED,
                        convertingStatus = "Konversi terhenti karena galat.",
                        errorMessage = e.localizedMessage ?: "Gagal mengonversi mod."
                    )
                }
            }
        }
    }

    fun openInspector(result: ConversionResult) {
        _uiState.update {
            it.copy(
                inspectedResult = result,
                selectedEntry = null,
                selectedEntryContent = null,
                refinerStreamText = null,
                refinerError = null
            )
        }
    }

    fun closeInspector() {
        _uiState.update {
            it.copy(
                inspectedResult = null,
                selectedEntry = null,
                selectedEntryContent = null,
                refinerStreamText = null,
                refinerError = null
            )
        }
    }

    fun selectInspectorEntry(entry: AddonArchiveEntry) {
        val result = _uiState.value.inspectedResult ?: return
        if (!entry.isText) {
            _uiState.update {
                it.copy(
                    selectedEntry = entry,
                    selectedEntryContent = "// File biner (${entry.sizeBytes} byte)\n// Path: ${entry.path}",
                    refinerStreamText = null,
                    refinerError = null
                )
            }
            return
        }

        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                builder.readEntryText(result.outputFilePath, entry.path)
            }
            _uiState.update {
                it.copy(
                    selectedEntry = entry,
                    selectedEntryContent = content,
                    refinerStreamText = null,
                    refinerError = null
                )
            }
        }
    }

    fun refineSelectedEntryWithAi(instruction: String) {
        val result = _uiState.value.inspectedResult ?: return
        val entry = _uiState.value.selectedEntry ?: return
        val currentContent = _uiState.value.selectedEntryContent ?: return
        if (!entry.isText || instruction.isBlank()) return
        if (_uiState.value.refinerModelOption.isPaid && !_uiState.value.proEntitlement.isProUnlocked) {
            _uiState.update {
                it.copy(
                    showProPaywallSheet = true,
                    toastMessage = "Buka paket ModForge Pro untuk memakai Gemini 4 Argon."
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefiningEntry = true,
                    refinerStreamText = "",
                    refinerError = null
                )
            }
            try {
                val finalCode = aiPorter.refineFileWithAiStream(
                    filePath = entry.path,
                    currentContent = currentContent,
                    userInstruction = instruction,
                    namespace = result.namespace,
                    modelOption = _uiState.value.refinerModelOption,
                    onChunk = { partial ->
                        _uiState.update { it.copy(refinerStreamText = partial) }
                    }
                )
                _uiState.update {
                    it.copy(
                        isRefiningEntry = false,
                        refinerStreamText = finalCode
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI refiner timed out", e)
                _uiState.update {
                    it.copy(
                        isRefiningEntry = false,
                        refinerError = "Permintaan AI timeout. Silakan coba lagi."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI refiner failed", e)
                _uiState.update {
                    it.copy(
                        isRefiningEntry = false,
                        refinerError = e.localizedMessage ?: "Gagal memproses kode dengan AI."
                    )
                }
            }
        }
    }

    fun applyRefinedEntryToMcaddon() {
        val result = _uiState.value.inspectedResult ?: return
        val entry = _uiState.value.selectedEntry ?: return
        val newContent = _uiState.value.refinerStreamText?.takeIf { it.isNotBlank() } ?: return

        viewModelScope.launch {
            val updatedResult = withContext(Dispatchers.IO) {
                builder.updateEntryInMcaddon(result, entry.path, newContent)
            }
            val updatedHistory = withContext(Dispatchers.IO) {
                builder.loadSavedConversions(outputDir)
            }
            _uiState.update { state ->
                state.copy(
                    inspectedResult = updatedResult,
                    latestResult = if (state.latestResult?.id == updatedResult.id) updatedResult else state.latestResult,
                    history = updatedHistory,
                    selectedEntryContent = newContent,
                    refinerStreamText = null,
                    toastMessage = "${entry.path.substringAfterLast('/')} diperbarui di .mcaddon!"
                )
            }
        }
    }

    fun clearSelectedEntry() {
        _uiState.update {
            it.copy(
                selectedEntry = null,
                selectedEntryContent = null,
                refinerStreamText = null,
                refinerError = null
            )
        }
    }

    fun exportMcaddonToUri(result: ConversionResult, targetUri: Uri) {
        viewModelScope.launch {
            runCatching {
                val context = getApplication<Application>()
                withContext(Dispatchers.IO) {
                    val srcFile = File(result.outputFilePath)
                    if (!srcFile.exists()) throw IllegalStateException("File .mcaddon tidak ditemukan.")
                    context.contentResolver.openOutputStream(targetUri)?.use { out ->
                        srcFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                    } ?: throw IllegalStateException("Gagal menulis ke lokasi tujuan.")
                }
            }.onSuccess {
                _uiState.update { it.copy(toastMessage = "Addon disimpan ke penyimpanan perangkat.") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Gagal menyimpan file.") }
            }
        }
    }

    fun deleteHistoryItem(result: ConversionResult) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                builder.deleteConversion(result)
            }
            val updated = withContext(Dispatchers.IO) {
                builder.loadSavedConversions(outputDir)
            }
            _uiState.update { state ->
                state.copy(
                    history = updated,
                    latestResult = if (state.latestResult?.id == result.id) null else state.latestResult,
                    toastMessage = "${result.outputFileName} dihapus."
                )
            }
        }
    }

    fun resetCurrentMod() {
        _uiState.update {
            it.copy(
                analysis = null,
                latestResult = null,
                errorMessage = null,
                showStatusScreen = false,
                conversionStage = ConversionStage.IDLE,
                conversionProgress = 0f,
                convertingStatus = null
            )
        }
    }

    fun consumeMessages() {
        _uiState.update { it.copy(errorMessage = null, toastMessage = null) }
    }

    private fun resolveFileName(uri: Uri): String? {
        val resolver = getApplication<Application>().contentResolver
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun normalizeVersion(raw: String): String {
        val nums = Regex("""\d+""").findAll(raw).map { it.value }.take(3).toMutableList()
        while (nums.size < 3) nums.add("0")
        return nums.joinToString(".")
    }

    override fun onCleared() {
        super.onCleared()
        billingManager.destroy()
    }
}
