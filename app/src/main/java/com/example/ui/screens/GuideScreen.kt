package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.billing.ProEntitlementState
import com.example.data.AppThemeMode
import com.example.ui.components.AppearanceSettingsCard
import com.example.ui.components.ProStatusBannerCard
import com.example.ui.components.SectionHeader

@Composable
fun GuideScreen(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    proEntitlement: ProEntitlementState = ProEntitlementState(),
    onOpenProPaywall: () -> Unit = {},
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AppearanceSettingsCard(
                selectedMode = themeMode,
                onSelectMode = onSelectThemeMode
            )

            ProStatusBannerCard(
                entitlement = proEntitlement,
                onOpenPaywall = onOpenProPaywall
            )

            SectionHeader(
                title = stringResource(R.string.guide_title),
                icon = Icons.AutoMirrored.Rounded.MenuBook
            )

            GuideCard(
                title = "1. Apa yang Dikonversi Otomatis?",
                icon = Icons.Rounded.CheckCircle,
                accentColor = MaterialTheme.colorScheme.primary,
                points = listOf(
                    "Metadata Mod: membaca META-INF/mods.toml (Forge), neoforge.mods.toml, fabric.mod.json, dan mcmod.info.",
                    "Tekstur & Atlas: mengekstrak PNG item & blok, lalu membuat textures/item_texture.json dan terrain_texture.json otomatis.",
                    "Definisi Item & Blok: membangun JSON minecraft:item, minecraft:block, dan loot_tables/blocks di Behavior Pack.",
                    "Resep Crafting & Furnace: menerjemahkan minecraft:crafting_shaped, crafting_shapeless, smelting, blasting, dan smoking ke format Bedrock.",
                    "Bahasa & Suara: memetakan en_us.json / en_us.lang ke RP/texts/en_US.lang serta menyertakan file .ogg ke sound_definitions.json.",
                    "Manifest Ganda Terhubung: BP & RP mendapat UUID v4 baru yang saling terhubung dalam satu file .mcaddon."
                )
            )

            GuideCard(
                title = "2. Batasan Teknis Java vs Bedrock",
                icon = Icons.Rounded.Code,
                accentColor = MaterialTheme.colorScheme.secondary,
                points = listOf(
                    "Minecraft Java memakai bytecode JVM (.class), sedangkan Bedrock Edition memakai JSON data-driven dan JavaScript Script API.",
                    "Logika pemrograman di file .class (AI mob custom, GUI mesin kompleks, event Forge/Fabric, atau sistem energi) tidak dapat dieksekusi langsung di Bedrock.",
                    "Gunakan Inspektor Paket dan Laporan Kompatibilitas setelah konversi untuk melihat daftar .class yang perlu ditulis ulang memakai @minecraft/server."
                )
            )

            GuideCard(
                title = "3. Cara Memasang .mcaddon di Android",
                icon = Icons.Rounded.InstallMobile,
                accentColor = MaterialTheme.colorScheme.tertiary,
                points = listOf(
                    "Setelah konversi selesai, tekan tombol 'Buka / Bagikan' lalu pilih Minecraft dari daftar aplikasi.",
                    "Minecraft Bedrock akan otomatis mengimpor Behavior Pack dan Resource Pack secara bersamaan.",
                    "Atau tekan 'Simpan .mcaddon' ke folder Download, lalu buka file tersebut lewat File Manager bawaan.",
                    "Saat membuat World baru di Minecraft Bedrock, aktifkan Behavior Pack dan Resource Pack hasil konversi di pengaturan World."
                )
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GuideCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    points: List<String>
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                points.forEach { point ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = accentColor
                        )
                        Text(
                            text = point,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
