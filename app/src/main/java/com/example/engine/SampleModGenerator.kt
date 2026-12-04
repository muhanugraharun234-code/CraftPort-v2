package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object SampleModGenerator {

    fun createSampleJavaMod(cacheDir: File): File {
        val dir = File(cacheDir, "demo_mods").apply { if (!exists()) mkdirs() }
        val file = File(dir, "emerald_forge_sample-1.20.1.jar")

        ZipOutputStream(FileOutputStream(file)).use { zos ->
            fun putText(path: String, text: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(text.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            fun putBytes(path: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(bytes)
                zos.closeEntry()
            }

            // 1. META-INF/mods.toml
            putText(
                "META-INF/mods.toml",
                """
                modLoader="javafml"
                loaderVersion="[47,)"
                license="MIT"
                [[mods]]
                modId="emeraldforge"
                version="1.4.0"
                displayName="Emerald Forge Tools"
                authors="RakaCraft"
                logoFile="logo.png"
                description='''Menambahkan pedang, beliung, apel energi, dan blok tempa zamrud.'''
                """.trimIndent()
            )

            // 2. Mod logo & pixel textures (including 16x32 animated strip & multi-face block)
            putBytes("logo.png", createPixelArtPng(Color.rgb(16, 185, 129), Color.rgb(245, 158, 11)))
            putBytes("assets/emeraldforge/textures/item/emerald_sword.png", createPixelArtPng(Color.rgb(46, 229, 157), Color.rgb(120, 72, 32)))
            putBytes("assets/emeraldforge/textures/item/emerald_pickaxe.png", createPixelArtPng(Color.rgb(16, 185, 129), Color.rgb(139, 90, 43)))
            putBytes("assets/emeraldforge/textures/item/emerald_apple.png", createPixelArtPng(Color.rgb(56, 189, 248), Color.rgb(46, 229, 157)))
            putBytes("assets/emeraldforge/textures/item/charged_emerald.png", createAnimatedStripPng(Color.rgb(56, 189, 248), Color.rgb(46, 229, 157)))
            putBytes("assets/emeraldforge/textures/block/emerald_forge_top.png", createPixelArtPng(Color.rgb(46, 229, 157), Color.rgb(245, 158, 11)))
            putBytes("assets/emeraldforge/textures/block/emerald_forge_side.png", createPixelArtPng(Color.rgb(30, 41, 59), Color.rgb(46, 229, 157)))
            putBytes("assets/emeraldforge/textures/block/raw_emerald_ore.png", createPixelArtPng(Color.rgb(71, 85, 105), Color.rgb(16, 185, 129)))

            // 3. Item & Block Models
            putText("assets/emeraldforge/models/item/emerald_sword.json", """{"parent":"minecraft:item/handheld","textures":{"layer0":"emeraldforge:item/emerald_sword"}}""")
            putText("assets/emeraldforge/models/item/emerald_pickaxe.json", """{"parent":"minecraft:item/handheld","textures":{"layer0":"emeraldforge:item/emerald_pickaxe"}}""")
            putText("assets/emeraldforge/models/item/emerald_apple.json", """{"parent":"minecraft:item/generated","textures":{"layer0":"emeraldforge:item/emerald_apple"}}""")
            putText("assets/emeraldforge/models/item/charged_emerald.json", """{"parent":"minecraft:item/generated","textures":{"layer0":"emeraldforge:item/charged_emerald"}}""")
            putText(
                "assets/emeraldforge/models/block/emerald_forge_block.json",
                """{"parent":"minecraft:block/cube_bottom_top","textures":{"top":"emeraldforge:block/emerald_forge_top","bottom":"emeraldforge:block/emerald_forge_side","side":"emeraldforge:block/emerald_forge_side"}}"""
            )
            putText(
                "assets/emeraldforge/models/block/raw_emerald_ore.json",
                """{"parent":"minecraft:block/cube_all","textures":{"all":"emeraldforge:block/raw_emerald_ore"}}"""
            )

            // 4. Multi-language (en_us & id_id)
            putText(
                "assets/emeraldforge/lang/en_us.json",
                """
                {
                  "item.emeraldforge.emerald_sword": "Emerald Sword",
                  "item.emeraldforge.emerald_pickaxe": "Emerald Pickaxe",
                  "item.emeraldforge.emerald_apple": "Emerald Apple",
                  "item.emeraldforge.charged_emerald": "Charged Emerald",
                  "block.emeraldforge.emerald_forge_block": "Emerald Forge Block",
                  "block.emeraldforge.raw_emerald_ore": "Raw Emerald Ore"
                }
                """.trimIndent()
            )
            putText(
                "assets/emeraldforge/lang/id_id.json",
                """
                {
                  "item.emeraldforge.emerald_sword": "Pedang Zamrud",
                  "item.emeraldforge.emerald_pickaxe": "Beliung Zamrud",
                  "item.emeraldforge.emerald_apple": "Apel Zamrud",
                  "item.emeraldforge.charged_emerald": "Zamrud Energi",
                  "block.emeraldforge.emerald_forge_block": "Blok Tempa Zamrud",
                  "block.emeraldforge.raw_emerald_ore": "Bijih Zamrud Mentah"
                }
                """.trimIndent()
            )

            // 5. Recipes (using Forge tags + vanilla + mod items)
            putText(
                "data/emeraldforge/recipes/emerald_sword.json",
                """
                {
                  "type": "minecraft:crafting_shaped",
                  "pattern": ["E", "E", "S"],
                  "key": {
                    "E": {"item": "emeraldforge:charged_emerald"},
                    "S": {"tag": "forge:rods/wooden"}
                  },
                  "result": {"item": "emeraldforge:emerald_sword", "count": 1}
                }
                """.trimIndent()
            )
            putText(
                "data/emeraldforge/recipes/emerald_pickaxe.json",
                """
                {
                  "type": "minecraft:crafting_shaped",
                  "pattern": ["EEE", " S ", " S "],
                  "key": {
                    "E": {"item": "emeraldforge:charged_emerald"},
                    "S": {"tag": "forge:rods/wooden"}
                  },
                  "result": {"item": "emeraldforge:emerald_pickaxe", "count": 1}
                }
                """.trimIndent()
            )
            putText(
                "data/emeraldforge/recipes/charged_emerald_smelt.json",
                """
                {
                  "type": "minecraft:smelting",
                  "ingredient": {"tag": "forge:gems/emerald"},
                  "result": "emeraldforge:charged_emerald",
                  "experience": 0.7,
                  "cookingtime": 200
                }
                """.trimIndent()
            )
            putText(
                "data/emeraldforge/recipes/emerald_forge_block.json",
                """
                {
                  "type": "minecraft:crafting_shapeless",
                  "ingredients": [
                    {"item": "emeraldforge:charged_emerald"},
                    {"tag": "forge:storage_blocks/iron"}
                  ],
                  "result": {"item": "emeraldforge:emerald_forge_block", "count": 1}
                }
                """.trimIndent()
            )

            // 6. Loot table for ore
            putText(
                "data/emeraldforge/loot_tables/blocks/raw_emerald_ore.json",
                """{"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"emeraldforge:charged_emerald"}]}]}"""
            )
        }

        return file
    }

    private fun createPixelArtPng(primary: Int, accent: Int): ByteArray {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)
        val p1 = Paint().apply { color = primary; isAntiAlias = false }
        val p2 = Paint().apply { color = accent; isAntiAlias = false }
        canvas.drawRect(2f, 2f, 14f, 14f, p1)
        canvas.drawRect(5f, 5f, 11f, 11f, p2)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun createAnimatedStripPng(primary: Int, accent: Int): ByteArray {
        val bmp = Bitmap.createBitmap(16, 32, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)
        val p1 = Paint().apply { color = primary; isAntiAlias = false }
        val p2 = Paint().apply { color = accent; isAntiAlias = false }
        canvas.drawRect(2f, 2f, 14f, 14f, p1)
        canvas.drawRect(5f, 5f, 11f, 11f, p2)
        canvas.drawRect(2f, 18f, 14f, 30f, p2)
        canvas.drawRect(5f, 21f, 11f, 27f, p1)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
