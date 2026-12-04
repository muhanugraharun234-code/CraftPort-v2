package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiModelOption
import com.example.model.ConversionResult
import com.example.model.JavaModAnalysis
import com.example.ui.components.FloatingIsometricBlockCanvas
import com.example.ui.components.LoaderBadgeChip
import com.example.ui.components.MinecraftXpProgressBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.VoxelCelebrationBurst
import com.example.ui.components.formatByteSize
import com.example.ui.components.rememberAnimatedCount
import com.example.ui.components.rememberChartRevealProgress
import com.example.viewmodel.ConversionStage
import com.example.viewmodel.ModConverterUiState
import kotlin.math.roundToInt

private data class AnalysisSlice(
    val label: String,
    val count: Int,
    val color: Color,
    val icon: ImageVector,
    val detail: String
)

private enum class PipelineStepState {
    DONE,
    ACTIVE,
    PENDING,
    SKIPPED,
    ERROR
}

private data class PipelineStepInfo(
    val title: String,
    val subtitle: String,
    val state: PipelineStepState
)

@Composable
fun ConversionStatusScreen(
    state: ModConverterUiState,
    onBack: () -> Unit,
    onRetryWithAi: () -> Unit,
    onSwitchToFreeAiAndRetry: () -> Unit,
    onRunOfflineFallback: () -> Unit,
    onOpenMinecraft: (ConversionResult) -> Unit,
    onShareMcaddon: (ConversionResult) -> Unit,
    onSaveMcaddon: (ConversionResult) -> Unit,
    onInspectResult: (ConversionResult) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val analysis = state.analysis
    val scrollState = rememberScrollState()

    val animatedProgress by animateFloatAsState(
        targetValue = state.conversionProgress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "conversion_progress_anim"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            StatusTopBar(
                modName = analysis?.metadata?.displayName ?: "ModForge",
                stage = state.conversionStage,
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                ConversionProgressHeroCard(
                    stage = state.conversionStage,
                    progress = animatedProgress,
                    statusMessage = state.convertingStatus,
                    useAiProDev = state.config.useAiProDevPorting,
                    aiModelOption = state.config.aiModelOption,
                    packName = state.config.packName.ifBlank { analysis?.metadata?.displayName ?: "Addon Bedrock" },
                    namespace = state.config.namespace.ifBlank { analysis?.metadata?.modId ?: "custom_addon" },
                    targetVersion = state.config.targetBedrockVersion
                )

                if (analysis != null) {
                    PackageAnalysisBreakdownCard(analysis = analysis)
                }

                AnimatedVisibility(visible = state.conversionStage == ConversionStage.FAILED && state.errorMessage != null) {
                    ErrorRecoveryCard(
                        errorMessage = state.errorMessage.orEmpty(),
                        useAiEnabled = state.config.useAiProDevPorting,
                        isPaidModel = state.config.aiModelOption.isPaid,
                        onRetry = onRetryWithAi,
                        onSwitchToFreeAi = onSwitchToFreeAiAndRetry,
                        onFallbackOffline = onRunOfflineFallback
                    )
                }

                AnimatedVisibility(visible = state.conversionStage == ConversionStage.COMPLETED && state.latestResult != null) {
                    state.latestResult?.let { result ->
                        StatusCompletedOutcomeCard(
                            result = result,
                            onOpenMinecraft = { onOpenMinecraft(result) },
                            onShare = { onShareMcaddon(result) },
                            onSave = { onSaveMcaddon(result) },
                            onInspect = { onInspectResult(result) }
                        )
                    }
                }

                if (state.conversionStage == ConversionStage.PARSING_JAR && analysis != null && !state.isConverting) {
                    Button(
                        onClick = onRetryWithAi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("status_start_conversion_button")
                    ) {
                        Icon(
                            imageVector = if (state.config.useAiProDevPorting) Icons.Rounded.AutoAwesome else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.config.useAiProDevPorting) {
                                "Mulai Porting AI Pro-Dev"
                            } else {
                                "Mulai Konversi ke .mcaddon"
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StatusTopBar(
    modName: String,
    stage: ConversionStage,
    onBack: () -> Unit
) {
    val (badgeLabel, badgeBg, badgeFg) = when (stage) {
        ConversionStage.MAPPING_ASSETS,
        ConversionStage.AI_PORTING,
        ConversionStage.PACKAGING_MCADDON -> Triple(
            "MEMPROSES",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        ConversionStage.COMPLETED -> Triple(
            "SELESAI",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        ConversionStage.FAILED -> Triple(
            "GAGAL",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        ConversionStage.PARSING_JAR,
        ConversionStage.IDLE -> Triple(
            "SIAP",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("status_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.btn_back)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.status_screen_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = modName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun ConversionProgressHeroCard(
    stage: ConversionStage,
    progress: Float,
    statusMessage: String?,
    useAiProDev: Boolean,
    aiModelOption: AiModelOption,
    packName: String,
    namespace: String,
    targetVersion: String
) {
    val percent = (progress * 100f).roundToInt().coerceIn(0, 100)
    val isError = stage == ConversionStage.FAILED
    val progressColor = when {
        isError -> MaterialTheme.colorScheme.error
        stage == ConversionStage.COMPLETED -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.tertiary
    }

    val steps = buildPipelineSteps(
        stage = stage,
        useAiProDev = useAiProDev,
        aiModelOption = aiModelOption
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FloatingIsometricBlockCanvas(
                    topColor = progressColor,
                    leftColor = MaterialTheme.colorScheme.surfaceVariant,
                    rightColor = MaterialTheme.colorScheme.outline,
                    sparkleColor = progressColor,
                    isActive = stage != ConversionStage.FAILED,
                    modifier = Modifier.size(56.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = packName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val modelMeta = if (useAiProDev) {
                        " • ${aiModelOption.displayName} (${aiModelOption.tierBadge})"
                    } else {
                        " • Konversi Lokal"
                    }
                    Text(
                        text = "$namespace • Bedrock $targetVersion$modelMeta",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = progressColor,
                    modifier = Modifier.testTag("conversion_percent_text")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isActivelyProcessing = stage == ConversionStage.MAPPING_ASSETS ||
                    stage == ConversionStage.AI_PORTING ||
                    stage == ConversionStage.PACKAGING_MCADDON
                MinecraftXpProgressBar(
                    progress = progress,
                    accentColor = progressColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    isConverting = isActivelyProcessing,
                    modifier = Modifier.testTag("conversion_progress_bar")
                )

                Text(
                    text = statusMessage ?: "Menunggu konversi dimulai...",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                steps.forEach { step ->
                    PipelineStepRow(step = step)
                }
            }
        }
    }
}

@Composable
private fun PipelineStepRow(step: PipelineStepInfo) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            when (step.state) {
                PipelineStepState.DONE -> Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selesai",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                PipelineStepState.ACTIVE -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.tertiary
                )
                PipelineStepState.ERROR -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "Gagal",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )
                PipelineStepState.SKIPPED, PipelineStepState.PENDING -> Icon(
                    imageVector = Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = "Menunggu",
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.titleSmall,
                color = when (step.state) {
                    PipelineStepState.SKIPPED, PipelineStepState.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
                    PipelineStepState.ERROR -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = step.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun buildPipelineSteps(
    stage: ConversionStage,
    useAiProDev: Boolean,
    aiModelOption: AiModelOption
): List<PipelineStepInfo> {
    fun stateFor(order: Int, activeOrder: Int): PipelineStepState {
        return when {
            stage == ConversionStage.COMPLETED -> PipelineStepState.DONE
            stage == ConversionStage.FAILED && order == activeOrder -> PipelineStepState.ERROR
            stage == ConversionStage.FAILED && order < activeOrder -> PipelineStepState.DONE
            stage == ConversionStage.FAILED -> PipelineStepState.PENDING
            order < activeOrder -> PipelineStepState.DONE
            order == activeOrder -> PipelineStepState.ACTIVE
            else -> PipelineStepState.PENDING
        }
    }

    val activeIdx = when (stage) {
        ConversionStage.IDLE -> 0
        ConversionStage.PARSING_JAR -> 1
        ConversionStage.MAPPING_ASSETS -> 2
        ConversionStage.AI_PORTING -> 3
        ConversionStage.PACKAGING_MCADDON -> 4
        ConversionStage.COMPLETED -> 5
        ConversionStage.FAILED -> 3
    }

    val step1 = PipelineStepInfo(
        title = "1. Ekstraksi & Analisis Arsip .jar",
        subtitle = "Membaca manifest mod, model, tag, dan constant pool .class",
        state = if (stage == ConversionStage.PARSING_JAR) PipelineStepState.DONE else stateFor(1, activeIdx)
    )
    val step2 = PipelineStepInfo(
        title = "2. Pemetaan Aset & Resep Bedrock",
        subtitle = "Menyelaraskan item, blok multi-sisi, atlas tekstur, dan resep",
        state = stateFor(2, activeIdx)
    )
    val step3 = if (useAiProDev) {
        PipelineStepInfo(
            title = "3. AI Porting: ${aiModelOption.displayName} (${aiModelOption.tierBadge})",
            subtitle = "Menulis Script API, tuning item/blok, dan entitas dengan Gemini",
            state = stateFor(3, activeIdx)
        )
    } else {
        PipelineStepInfo(
            title = "3. AI Pro-Dev Porting (Dinonaktifkan)",
            subtitle = "Menggunakan konversi deterministik & stub Script API lokal",
            state = PipelineStepState.SKIPPED
        )
    }
    val step4 = PipelineStepInfo(
        title = "4. Pengemasan .mcaddon (BP & RP)",
        subtitle = "Membangun manifest UUID ganda & memvalidasi arsip siap pasang",
        state = stateFor(4, activeIdx)
    )

    return listOf(step1, step2, step3, step4)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackageAnalysisBreakdownCard(analysis: JavaModAnalysis) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val violetAccent = Color(0xFFA78BFA)
    val roseAccent = Color(0xFFFB7185)

    val texturesAndSounds = analysis.itemTextures.size + analysis.blockTextures.size + analysis.otherTextureCount + analysis.soundFiles.size
    val recipesAndLoot = analysis.recipes.size + analysis.lootTableCount
    val langAndClasses = analysis.langEntries.size + analysis.javaClassCount

    val slices = listOf(
        AnalysisSlice(
            label = "Item & Peralatan",
            count = analysis.itemInfos.size,
            color = primary,
            icon = Icons.Rounded.Inventory2,
            detail = "${analysis.itemInfos.size} definisi item & alat"
        ),
        AnalysisSlice(
            label = "Blok & Geometri",
            count = analysis.blockInfos.size,
            color = secondary,
            icon = Icons.Rounded.ViewInAr,
            detail = "${analysis.blockInfos.size} blok (${analysis.modelCount} model)"
        ),
        AnalysisSlice(
            label = "Resep & Loot Table",
            count = recipesAndLoot,
            color = tertiary,
            icon = Icons.Rounded.Construction,
            detail = "${analysis.recipes.size} resep • ${analysis.lootTableCount} loot table"
        ),
        AnalysisSlice(
            label = "Tekstur & Audio",
            count = texturesAndSounds,
            color = violetAccent,
            icon = Icons.Rounded.GraphicEq,
            detail = "${analysis.itemTextures.size + analysis.blockTextures.size + analysis.otherTextureCount} PNG • ${analysis.soundFiles.size} OGG"
        ),
        AnalysisSlice(
            label = "Bahasa & Kelas Java",
            count = langAndClasses,
            color = roseAccent,
            icon = Icons.Rounded.Translate,
            detail = "${analysis.langEntries.size} string bahasa • ${analysis.javaClassCount} .class"
        )
    )

    val totalUnits = slices.sumOf { it.count }.coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(
            title = stringResource(R.string.status_breakdown_title),
            icon = Icons.Rounded.FolderZip,
            trailing = {
                LoaderBadgeChip(loader = analysis.metadata.loader)
            }
        )

        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.testTag("package_analysis_breakdown_card")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    val chartReveal = rememberChartRevealProgress(analysis.sourceFileName)
                    val totalAssetCount = slices.sumOf { it.count }
                    val animatedTotalCount = rememberAnimatedCount(totalAssetCount)

                    // Custom Animated Canvas Donut Chart
                    Box(
                        modifier = Modifier.size(132.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val trackColor = MaterialTheme.colorScheme.surfaceVariant
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 18.dp.toPx()
                            val diameter = size.minDimension - strokeWidth
                            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                            val arcSize = Size(diameter, diameter)

                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth)
                            )

                            var startAngle = -90f
                            val nonZero = slices.filter { it.count > 0 }
                            val gap = if (nonZero.size > 1) 4f else 0f
                            nonZero.forEach { slice ->
                                val fullSweep = ((slice.count.toFloat() / totalUnits.toFloat()) * 360f - gap).coerceAtLeast(2f)
                                val sweep = fullSweep * chartReveal
                                if (sweep > 0.5f) {
                                    drawArc(
                                        color = slice.color,
                                        startAngle = startAngle,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                    )
                                }
                                startAngle += fullSweep + gap
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = animatedTotalCount.toString(),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "TOTAL ASET",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = analysis.sourceFileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Ukuran: ${formatByteSize(analysis.sourceSizeBytes)} • Mod ID: ${analysis.metadata.modId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (analysis.classScan.detectedHookHints.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                analysis.classScan.detectedHookHints.forEach { hint ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Code,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = hint,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Stacked Proportional Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    slices.filter { it.count > 0 }.forEach { slice ->
                        Box(
                            modifier = Modifier
                                .weight(slice.count.toFloat().coerceAtLeast(0.5f))
                                .height(10.dp)
                                .background(slice.color)
                        )
                    }
                }

                // Detailed Breakdown Rows
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    slices.forEach { slice ->
                        val ratio = if (slices.sumOf { it.count } > 0) {
                            slice.count.toFloat() / totalUnits.toFloat()
                        } else {
                            0f
                        }
                        val pct = (ratio * 100f).roundToInt()

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(slice.color)
                                    )
                                    Icon(
                                        imageVector = slice.icon,
                                        contentDescription = null,
                                        tint = slice.color,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = slice.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "${slice.count} ($pct%)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = slice.color,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            )
                            Text(
                                text = slice.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorRecoveryCard(
    errorMessage: String,
    useAiEnabled: Boolean,
    isPaidModel: Boolean,
    onRetry: () -> Unit,
    onSwitchToFreeAi: () -> Unit,
    onFallbackOffline: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Proses Porting Gagal",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isPaidModel) {
                OutlinedButton(
                    onClick = onSwitchToFreeAi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("status_switch_free_ai_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Coba Model Gratis (Gemini 4 Hydrogen)")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("status_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Coba Lagi")
                }
                if (useAiEnabled) {
                    OutlinedButton(
                        onClick = onFallbackOffline,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("status_offline_fallback_button")
                    ) {
                        Text("Konversi Lokal", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCompletedOutcomeCard(
    result: ConversionResult,
    onOpenMinecraft: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onInspect: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        ),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            VoxelCelebrationBurst(
                primaryColor = MaterialTheme.colorScheme.primary,
                secondaryColor = MaterialTheme.colorScheme.secondary,
                tertiaryColor = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.matchParentSize()
            )
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Hasil Paket: ${result.outputFileName} (${formatByteSize(result.outputSizeBytes)})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val modelSuffix = result.usedAiModelLabel?.let { " • AI: $it" } ?: ""
                Text(
                    text = "Total ${result.entries.size} file terpaket di Behavior Pack & Resource Pack.$modelSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onOpenMinecraft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("status_open_minecraft_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_open_minecraft), maxLines = 1)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("status_share_mcaddon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_share_mcaddon),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onSave,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("status_save_mcaddon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_export_mcaddon),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onInspect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("status_inspect_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ListAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${stringResource(R.string.btn_inspect_files)} (${result.entries.size} file)", maxLines = 1)
                }
            }
        }
    }
}
