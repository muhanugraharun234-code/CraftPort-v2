package com.example

import com.example.ai.AiBlockTuning
import com.example.ai.AiEntitySkeleton
import com.example.ai.AiItemTuning
import com.example.ai.AiPortingPlan
import com.example.engine.BedrockAddonBuilder
import com.example.engine.ItemArchetype
import com.example.engine.JavaModParser
import com.example.engine.JavaToBedrockMapper
import com.example.engine.JsonCodec
import com.example.engine.PngHelper
import com.example.engine.arr
import com.example.engine.num
import com.example.engine.obj
import com.example.engine.str
import com.example.model.ConversionConfig
import com.example.model.ModLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModConverterEngineTest {

    @Test
    fun `sanitizeZipPath rejects traversal and normalizes slashes`() {
        assertNull(JavaModParser.sanitizeZipPath("../secret.txt"))
        assertNull(JavaModParser.sanitizeZipPath("assets/../../evil.json"))
        assertEquals(
            "assets/mymod/textures/item/ruby.png",
            JavaModParser.sanitizeZipPath("\\assets\\mymod\\textures\\item\\ruby.png")
        )
    }

    @Test
    fun `tag mapper resolves forge and fabric tags to bedrock vanilla items`() {
        assertEquals(
            "minecraft:stick",
            JavaToBedrockMapper.mapIngredientOrResult("forge:rods/wooden", true, "rubymod", "ruby_br")
        )
        assertEquals(
            "minecraft:iron_ingot",
            JavaToBedrockMapper.mapIngredientOrResult("c:iron_ingots", true, "rubymod", "ruby_br")
        )
        assertEquals(
            "ruby_br:ruby_gem",
            JavaToBedrockMapper.mapIngredientOrResult("rubymod:ruby_gem", false, "rubymod", "ruby_br")
        )
    }

    @Test
    fun `full jar to mcaddon conversion builds valid BP RP manifests, items, multi-face blocks, recipes, entities, and scripts`() {
        val tempDir = Files.createTempDirectory("modforge_test").toFile()
        val tempJar = File(tempDir, "rubymod-1.20.1.jar")
        val pngBytes = PngHelper.generatePackIconPng("ruby")

        try {
            ZipOutputStream(FileOutputStream(tempJar)).use { zos ->
                fun putText(name: String, content: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                fun putBytes(name: String, bytes: ByteArray) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(bytes)
                    zos.closeEntry()
                }

                putText(
                    "META-INF/mods.toml",
                    """
                    modLoader="javafml"
                    [[mods]]
                    modId="rubymod"
                    version="2.1.0"
                    displayName="Ruby Craft"
                    authors="DevID"
                    description='''Menambahkan pedang ruby dan blok tempa.'''
                    """.trimIndent()
                )
                putBytes("assets/rubymod/textures/item/ruby_sword.png", pngBytes)
                putBytes("assets/rubymod/textures/block/ruby_forge_top.png", pngBytes)
                putBytes("assets/rubymod/textures/block/ruby_forge_side.png", pngBytes)
                putText(
                    "assets/rubymod/models/item/ruby_sword.json",
                    """{"parent":"minecraft:item/handheld","textures":{"layer0":"rubymod:item/ruby_sword"}}"""
                )
                putText(
                    "assets/rubymod/models/block/ruby_forge.json",
                    """{"parent":"minecraft:block/cube_bottom_top","textures":{"top":"rubymod:block/ruby_forge_top","bottom":"rubymod:block/ruby_forge_side","side":"rubymod:block/ruby_forge_side"}}"""
                )
                putText(
                    "assets/rubymod/lang/en_us.json",
                    """{"item.rubymod.ruby_sword":"Ruby Sword","block.rubymod.ruby_forge":"Ruby Forge"}"""
                )
                putText(
                    "assets/rubymod/lang/id_id.json",
                    """{"item.rubymod.ruby_sword":"Pedang Ruby","block.rubymod.ruby_forge":"Tempa Ruby"}"""
                )
                putText(
                    "data/rubymod/recipes/ruby_sword.json",
                    """
                    {
                      "type": "minecraft:crafting_shaped",
                      "pattern": ["R", "R", "S"],
                      "key": {
                        "R": {"tag": "forge:gems/diamond"},
                        "S": {"tag": "forge:rods/wooden"}
                      },
                      "result": {"item": "rubymod:ruby_sword", "count": 1}
                    }
                    """.trimIndent()
                )
            }

            val analysis = JavaModParser().parseJar(tempJar, tempJar.name)
            assertEquals("rubymod", analysis.metadata.modId)
            assertEquals(ModLoader.FORGE, analysis.metadata.loader)
            assertEquals(1, analysis.itemInfos.size)
            assertEquals(ItemArchetype.SWORD, analysis.itemInfos.first().archetype)
            assertEquals(1, analysis.blockInfos.size)
            assertTrue(analysis.blockInfos.first().faceTextures.containsKey("up"))
            assertTrue(analysis.langMapsByLocale.containsKey("id_id"))

            val aiPlan = AiPortingPlan(
                scriptApiJs = """import { world } from "@minecraft/server"; // Pro Dev""",
                itemTunings = listOf(AiItemTuning("ruby_sword", damage = 9, maxDurability = 2000, nutrition = null, effectHint = null)),
                blockTunings = listOf(AiBlockTuning("ruby_forge", lightEmission = 10, secondsToDestroy = 2.0, explosionResistance = 12.0)),
                entitySkeletons = listOf(AiEntitySkeleton("ruby_golem", "Ruby Golem", health = 40, movementSpeed = 0.25, attackDamage = 6)),
                architectNotes = listOf("Porting AI selesai.")
            )

            val builder = BedrockAddonBuilder()
            val outDir = File(tempDir, "out")
            val result = builder.buildMcaddon(
                analysis = analysis,
                config = ConversionConfig(packName = "Ruby Craft", namespace = "ruby_br", targetBedrockVersion = "1.21.50"),
                outputDir = outDir,
                aiPlan = aiPlan
            )

            assertTrue(File(result.outputFilePath).exists())
            assertTrue(result.aiPoweredPort)
            assertTrue(result.generatedScriptApi)
            assertEquals(1, result.convertedItemsCount)
            assertEquals(1, result.convertedBlocksCount)
            assertEquals(1, result.convertedRecipesCount)

            // Verify BP & RP manifests (no circular dependency in RP)
            val bpManifest = JsonCodec.parseObject(builder.readEntryText(result.outputFilePath, "ruby_br_BP/manifest.json"))
            assertNotNull(bpManifest)
            assertEquals(2, bpManifest!!.arr("modules")?.size) // data + script
            val rpManifest = JsonCodec.parseObject(builder.readEntryText(result.outputFilePath, "ruby_br_RP/manifest.json"))
            assertNotNull(rpManifest)
            assertNull(rpManifest!!["dependencies"]) // no circular dependency!

            // Verify Sword JSON has Bedrock 1.21 icon & AI damage tuning
            val swordJson = JsonCodec.parseObject(builder.readEntryText(result.outputFilePath, "ruby_br_BP/items/ruby_sword.json"))
            val comps = swordJson!!.obj("minecraft:item")!!.obj("components")!!
            assertEquals(9, comps.obj("minecraft:damage")!!.num("value")!!.toInt())
            assertEquals("ruby_br_ruby_sword", comps.obj("minecraft:icon")!!.obj("textures")!!.str("default"))

            // Verify Block JSON has light_emission = 10 and multi-face material_instances
            val blockJson = JsonCodec.parseObject(builder.readEntryText(result.outputFilePath, "ruby_br_BP/blocks/ruby_forge.json"))
            val bComps = blockJson!!.obj("minecraft:block")!!.obj("components")!!
            assertEquals(10, bComps.num("minecraft:light_emission")!!.toInt())
            assertNotNull(bComps.obj("minecraft:material_instances")!!.obj("up"))

            // Verify Recipe mapped forge tags properly
            val recipeJson = JsonCodec.parseObject(builder.readEntryText(result.outputFilePath, "ruby_br_BP/recipes/ruby_sword.json"))
            val keys = recipeJson!!.obj("minecraft:recipe_shaped")!!.obj("key")!!
            assertEquals("minecraft:diamond", keys.obj("R")!!.str("item"))
            assertEquals("minecraft:stick", keys.obj("S")!!.str("item"))

            // Verify Entity skeleton & multi-locale lang
            assertTrue(result.entries.any { it.path == "ruby_br_BP/entities/ruby_golem.json" })
            assertTrue(result.entries.any { it.path == "ruby_br_RP/texts/id_ID.lang" })
            assertFalse(builder.readEntryText(result.outputFilePath, "ruby_br_RP/texts/id_ID.lang").isBlank())

            // Verify live archive update
            val updated = builder.updateEntryInMcaddon(result, "ruby_br_BP/scripts/main.js", "// updated")
            assertEquals("// updated", builder.readEntryText(updated.outputFilePath, "ruby_br_BP/scripts/main.js"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
