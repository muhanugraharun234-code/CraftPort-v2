package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConversionConfig
import com.example.model.ConversionResult
import com.example.model.JavaModAnalysis
import com.example.ui.components.AiModelSelectorSection
import com.example.ui.components.CompatibilityNoteCard
import com.example.ui.components.FloatingIsometricBlockCanvas
import com.example.ui.components.LoaderBadgeChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatTile
import com.example.ui.components.VoxelCelebrationBurst
import com.example.ui.components.formatByteSize
import com.example.viewmodel.ModConverterUiState

@Composable
fun ConverterScreen(
    state: ModConverterUiState,
    onPickJar: () -> Unit,
    onLoadSample: () -> Unit,
    onResetMod: () -> Unit,
    onUpdateConfig: ((ConversionConfig) -> ConversionConfig) -> Unit,
    onStartConversion: () -> Unit,
    onOpenStatus: () -> Unit,
    onRequestUnlockPro: () -> Unit,
    onOpenInMinecraft: (ConversionResult) -> Unit,
    onSaveMcaddon: (ConversionResult) -> Unit,
    onShareMcaddon: (ConversionResult) -> Unit,
    onInspectResult: (ConversionResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            HeroForgeBanner(
                hasAnalysis = state.analysis != null,
                isAnalyzing = state.isAnalyzing,
                onPickJar = onPickJar,
                onLoadSample = onLoadSample,
                onResetMod = onResetMod
            )

            AnimatedVisibility(
                visible = state.analysis != null,
                enter = fadeIn() + slideInVertically { it / 8 }
            ) {
                state.analysis?.let { analysis ->
                    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        ModAnalysisCard(
                            analysis = analysis,
                            onOpenStatus = onOpenStatus
                        )

                        ConversionConfiguratorCard(
                            config = state.config,
                            isProUnlocked = state.proEntitlement.isProUnlocked,
                            isConverting = state.isConverting,
                            convertingStatus = state.convertingStatus,
                            onUpdateConfig = onUpdateConfig,
                            onRequestUnlockPro = onRequestUnlockPro,
                            onStartConversion = onStartConversion
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = state.latestResult != null,
                enter = fadeIn() + slideInVertically { it / 8 }
            ) {
                state.latestResult?.let { result ->
                    ConversionSuccessCard(
                        result = result,
                        onOpenMinecraft = { onOpenInMinecraft(result) },
                        onSave = { onSaveMcaddon(result) },
                        onShare = { onShareMcaddon(result) },
                        onInspect = { onInspectResult(result) },
                        onOpenStatus = onOpenStatus
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HeroForgeBanner(
    hasAnalysis: Boolean,
    isAnalyzing: Boolean,
    onPickJar: () -> Unit,
    onLoadSample: () -> Unit,
    onResetMod: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_forge_banner_1796391338732),
                contentDescription = "Ilustrasi bengkel konversi voxel ModForge",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(MaterialTheme.shapes.extraLarge)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC0B1016),
                                Color(0xE60B1016),
                                Color(0xFA0B1016)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = stringResource(R.string.hero_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    if (hasAnalysis) {
                        TextButton(
                            onClick = onResetMod,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("reset_mod_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color(0xFF94A3B8)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Reset",
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.hero_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color(0xFFF8FAFC)
                        )
                        Text(
                            text = stringResource(R.string.hero_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFCBD5E1)
                        )
                    }

                    FloatingIsometricBlockCanvas(
                        topColor = Color(0xFF34D399),
                        leftColor = Color(0xFF1E293B),
                        rightColor = Color(0xFF0F172A),
                        sparkleColor = MaterialTheme.colorScheme.primary,
                        isActive = true,
                        modifier = Modifier.size(84.dp)
                    )
                }

                if (isAnalyzing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp)),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPickJar,
                        enabled = !isAnalyzing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("pick_jar_button"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasAnalysis) stringResource(R.string.btn_change_jar) else stringResource(R.string.btn_pick_jar),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onLoadSample,
                        enabled = !isAnalyzing,
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .testTag("load_sample_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.secondary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_load_demo),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModAnalysisCard(
    analysis: JavaModAnalysis,
    onOpenStatus: () -> Unit
) {
    var showAssetPreview by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(
            title = stringResource(R.string.section_detected_mod),
            icon = Icons.Rounded.Extension,
            trailing = {
                LoaderBadgeChip(loader = analysis.metadata.loader)
            }
        )

        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = analysis.metadata.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${analysis.sourceFileName} • ${formatByteSize(analysis.sourceSizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetaInfoPill(
                        label = "Mod ID",
                        value = analysis.metadata.modId,
                        modifier = Modifier.weight(1f)
                    )
                    MetaInfoPill(
                        label = "Versi",
                        value = analysis.metadata.version,
                        modifier = Modifier.weight(0.75f)
                    )
                    MetaInfoPill(
                        label = ".class",
                        value = analysis.javaClassCount.toString(),
                        modifier = Modifier.weight(0.65f)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile(
                            icon = Icons.Rounded.Inventory2,
                            count = analysis.itemInfos.size,
                            label = stringResource(R.string.stat_items),
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            icon = Icons.Rounded.ViewInAr,
                            count = analysis.blockInfos.size,
                            label = stringResource(R.string.stat_blocks),
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            icon = Icons.Rounded.Construction,
                            count = analysis.recipes.size,
                            label = stringResource(R.string.stat_recipes),
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile(
                            icon = Icons.Rounded.Image,
                            count = analysis.itemTextures.size + analysis.blockTextures.size,
                            label = stringResource(R.string.stat_textures),
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            icon = Icons.Rounded.Translate,
                            count = analysis.langEntries.size,
                            label = stringResource(R.string.stat_lang),
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            icon = Icons.Rounded.GraphicEq,
                            count = analysis.soundFiles.size,
                            label = stringResource(R.string.stat_sounds),
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Expandable Asset Preview before converting
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showAssetPreview = !showAssetPreview }
                        .testTag("toggle_asset_preview")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pratinjau Daftar Item, Blok & Resep (${analysis.itemInfos.size + analysis.blockInfos.size + analysis.recipes.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = if (showAssetPreview) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                AnimatedVisibility(visible = showAssetPreview) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (analysis.itemInfos.isNotEmpty()) {
                            Text(
                                text = "Item Terdeteksi:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            analysis.itemInfos.take(12).forEach { item ->
                                Text(
                                    text = "• ${item.displayName} (${item.id}) — ${item.archetype.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (analysis.blockInfos.isNotEmpty()) {
                            Text(
                                text = "Blok Terdeteksi:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            analysis.blockInfos.take(12).forEach { blk ->
                                Text(
                                    text = "• ${blk.displayName} (${blk.id}) — ${blk.faceTextures.size} sisi tekstur",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (analysis.recipes.isNotEmpty()) {
                            Text(
                                text = "Resep Terdeteksi:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            analysis.recipes.take(12).forEach { rec ->
                                Text(
                                    text = "• ${rec.id} [${rec.type.label}] -> ${rec.resultItem}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (analysis.warnings.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        analysis.warnings.forEach { warning ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Code,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Text(
                                    text = warning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenStatus,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_status_screen_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_view_status))
                }
            }
        }
    }
}

@Composable
private fun MetaInfoPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = MaterialTheme.shapes.small
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConversionConfiguratorCard(
    config: ConversionConfig,
    isProUnlocked: Boolean,
    isConverting: Boolean,
    convertingStatus: String?,
    onUpdateConfig: ((ConversionConfig) -> ConversionConfig) -> Unit,
    onRequestUnlockPro: () -> Unit,
    onStartConversion: () -> Unit
) {
    val bedrockTargets = listOf("1.21.50", "1.20.80", "1.19.50")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(
            title = stringResource(R.string.section_conversion_config),
            icon = Icons.Rounded.Build
        )

        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Featured AI Pro-Dev Toggle Card
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (config.useAiProDevPorting) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (config.useAiProDevPorting) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(20.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.toggle_ai_pro_dev),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.toggle_ai_pro_dev_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = config.useAiProDevPorting,
                            onCheckedChange = { c -> onUpdateConfig { it.copy(useAiProDevPorting = c) } },
                            modifier = Modifier.testTag("toggle_ai_pro_dev")
                        )
                    }
                }

                AnimatedVisibility(visible = config.useAiProDevPorting) {
                    AiModelSelectorSection(
                        selectedModel = config.aiModelOption,
                        isProUnlocked = isProUnlocked,
                        onSelectModel = { model ->
                            onUpdateConfig { it.copy(aiModelOption = model) }
                        },
                        onRequestUnlockPro = onRequestUnlockPro
                    )
                }

                OutlinedTextField(
                    value = config.packName,
                    onValueChange = { v -> onUpdateConfig { it.copy(packName = v) } },
                    label = { Text(stringResource(R.string.field_pack_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pack_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = config.namespace,
                        onValueChange = { v ->
                            onUpdateConfig {
                                it.copy(namespace = v.lowercase().replace(Regex("[^a-z0-9_]"), "_"))
                            }
                        },
                        label = { Text(stringResource(R.string.field_namespace)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("namespace_input")
                    )

                    OutlinedTextField(
                        value = config.packVersion,
                        onValueChange = { v -> onUpdateConfig { it.copy(packVersion = v) } },
                        label = { Text(stringResource(R.string.field_pack_version)) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.7f)
                            .testTag("version_input")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.field_target_version),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        bedrockTargets.forEach { ver ->
                            val selected = config.targetBedrockVersion == ver
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateConfig { it.copy(targetBedrockVersion = ver) } },
                                label = { Text("Bedrock $ver") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("target_version_$ver")
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ConfigSwitchRow(
                    label = stringResource(R.string.toggle_items),
                    checked = config.convertItems,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(convertItems = c) } },
                    testTag = "toggle_items"
                )
                ConfigSwitchRow(
                    label = stringResource(R.string.toggle_blocks),
                    checked = config.convertBlocks,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(convertBlocks = c) } },
                    testTag = "toggle_blocks"
                )
                ConfigSwitchRow(
                    label = stringResource(R.string.toggle_recipes),
                    checked = config.convertRecipes,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(convertRecipes = c) } },
                    testTag = "toggle_recipes"
                )
                ConfigSwitchRow(
                    label = stringResource(R.string.toggle_textures),
                    checked = config.convertTextures,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(convertTextures = c) } },
                    testTag = "toggle_textures"
                )
                ConfigSwitchRow(
                    label = stringResource(R.string.toggle_crop_anim),
                    checked = config.cropAnimatedTextures,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(cropAnimatedTextures = c) } },
                    testTag = "toggle_crop_anim"
                )
                ConfigSwitchRow(
                    label = stringResource(R.string.toggle_lang),
                    checked = config.convertLang,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(convertLang = c) } },
                    testTag = "toggle_lang"
                )
                ConfigSwitchRow(
                    label = stringResource(R.string.toggle_sounds),
                    checked = config.convertSounds,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(convertSounds = c) } },
                    testTag = "toggle_sounds"
                )
                ConfigSwitchRow(
                    label = stringResource(R.string.toggle_script_api),
                    checked = config.includeScriptApi,
                    onCheckedChange = { c -> onUpdateConfig { it.copy(includeScriptApi = c) } },
                    testTag = "toggle_script_api"
                )

                Button(
                    onClick = onStartConversion,
                    enabled = !isConverting && config.namespace.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("start_convert_button")
                ) {
                    if (isConverting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = convertingStatus ?: stringResource(R.string.converting_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Icon(
                            imageVector = if (config.useAiProDevPorting) Icons.Rounded.AutoAwesome else Icons.Rounded.DataObject,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (config.useAiProDevPorting) {
                                "Porting dengan AI Pro-Dev (.mcaddon)"
                            } else {
                                stringResource(R.string.btn_start_convert)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ConversionSuccessCard(
    result: ConversionResult,
    onOpenMinecraft: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onInspect: () -> Unit,
    onOpenStatus: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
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
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.result_success_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${result.outputFileName} • ${formatByteSize(result.outputSizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (result.aiPoweredPort) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = result.usedAiModelLabel ?: "AI PRO-DEV",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Output: ${result.convertedItemsCount} item, ${result.convertedBlocksCount} blok, ${result.convertedRecipesCount} resep, ${result.convertedTexturesCount} tekstur" +
                            if (result.generatedScriptApi) " + Script API" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "BP UUID: ${result.bpUuid}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "RP UUID: ${result.rpUuid}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                result.compatibilityNotes.forEach { note ->
                    CompatibilityNoteCard(note = note)
                }
            }

            Button(
                onClick = onOpenMinecraft,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("open_minecraft_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.btn_open_minecraft))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSave,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_mcaddon_button")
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

                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("share_mcaddon_button")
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
            }

            OutlinedButton(
                onClick = onInspect,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("inspect_package_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ListAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("${stringResource(R.string.btn_inspect_files)} (${result.entries.size} file)")
            }

            OutlinedButton(
                onClick = onOpenStatus,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("success_open_status_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.btn_view_status))
            }
        }
        }
    }
}
