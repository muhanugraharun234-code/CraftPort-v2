package com.example.engine

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.Locale

data class ClassScanSummary(
    val classCount: Int = 0,
    val hasEntities: Boolean = false,
    val hasCustomGuiOrContainers: Boolean = false,
    val hasEventsOrTickLogic: Boolean = false,
    val hasBlockEntities: Boolean = false,
    val hasCustomEffects: Boolean = false,
    val discoveredEntityIds: List<String> = emptyList(),
    val detectedHookHints: List<String> = emptyList()
)

/**
 * Passively reads JVM Constant Pool UTF-8 entries inside .class files (0xCAFEBABE)
 * without loading or executing any Java bytecode.
 */
object ClassBytecodeScanner {

    fun scanClasses(classByteEntries: Sequence<Pair<String, ByteArray>>): ClassScanSummary {
        var count = 0
        var hasEntities = false
        var hasContainers = false
        var hasEvents = false
        var hasBlockEntities = false
        var hasEffects = false
        val entityIds = linkedSetOf<String>()
        val hints = linkedSetOf<String>()

        for ((path, bytes) in classByteEntries) {
            count++
            val strings = readConstantPoolUtf8(bytes)
            val simpleClassName = path.substringAfterLast('/').substringBeforeLast('.')

            var classLooksLikeEntity = false
            for (str in strings) {
                when {
                    str.contains("EntityType") || str.contains("PathfinderMob") ||
                        str.contains("net/minecraft/world/entity/Mob") ||
                        str.contains("net/minecraft/world/entity/monster/Monster") -> {
                        hasEntities = true
                        classLooksLikeEntity = true
                        hints.add("Entitas / Mob")
                    }
                    str.contains("AbstractContainerMenu") || str.contains("MenuType") || str.contains("Screen") -> {
                        hasContainers = true
                        hints.add("GUI / Container")
                    }
                    str.contains("SubscribeEvent") || str.contains("ServerTickEvent") ||
                        str.contains("ClientTickEvent") || str.contains("UseOnContext") -> {
                        hasEvents = true
                        hints.add("Event / Tick Hook")
                    }
                    str.contains("BlockEntity") || str.contains("TileEntity") -> {
                        hasBlockEntities = true
                        hints.add("Block Entity / Mesin")
                    }
                    str.contains("MobEffect") || str.contains("Potion") -> {
                        hasEffects = true
                        hints.add("Efek Status")
                    }
                }
            }

            if (classLooksLikeEntity && simpleClassName.endsWith("Entity") && simpleClassName.length > 6) {
                val stem = camelToSnake(simpleClassName.removeSuffix("Entity"))
                if (stem.isNotEmpty()) entityIds.add(stem)
            }
        }

        return ClassScanSummary(
            classCount = count,
            hasEntities = hasEntities,
            hasCustomGuiOrContainers = hasContainers,
            hasEventsOrTickLogic = hasEvents,
            hasBlockEntities = hasBlockEntities,
            hasCustomEffects = hasEffects,
            discoveredEntityIds = entityIds.toList(),
            detectedHookHints = hints.toList()
        )
    }

    fun readConstantPoolUtf8(classBytes: ByteArray): List<String> {
        if (classBytes.size < 10) return emptyList()
        val result = mutableListOf<String>()
        runCatching {
            val dis = DataInputStream(ByteArrayInputStream(classBytes))
            val magic = dis.readInt()
            if (magic != 0xCAFEBABE.toInt()) return emptyList()
            dis.readUnsignedShort() // minor
            dis.readUnsignedShort() // major
            val cpCount = dis.readUnsignedShort()
            var i = 1
            while (i < cpCount) {
                val tag = dis.readUnsignedByte()
                when (tag) {
                    1 -> { // CONSTANT_Utf8
                        val len = dis.readUnsignedShort()
                        val buf = ByteArray(len)
                        dis.readFully(buf)
                        result.add(String(buf, Charsets.UTF_8))
                    }
                    7, 8, 16, 19, 20 -> dis.readUnsignedShort()
                    3, 4, 9, 10, 11, 12, 17, 18 -> dis.readInt()
                    5, 6 -> {
                        dis.readLong()
                        i++ // double/long occupy 2 slots
                    }
                    15 -> {
                        dis.readUnsignedByte()
                        dis.readUnsignedShort()
                    }
                    else -> return result
                }
                i++
            }
        }
        return result
    }

    private fun camelToSnake(input: String): String {
        return input.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_]"), "_")
            .trim('_')
    }
}
