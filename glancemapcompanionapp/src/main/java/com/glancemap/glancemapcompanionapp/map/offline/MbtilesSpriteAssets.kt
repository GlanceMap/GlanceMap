package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonParser
import java.io.DataInputStream
import java.io.File

internal fun validMbtilesSprites(
    root: File,
    name: String,
): Boolean =
    listOf("", "@2x").all { scale ->
        validSpriteJson(mbtilesLocalAsset(root, "$name$scale.json")) &&
            validSpritePng(mbtilesLocalAsset(root, "$name$scale.png"))
    }

private fun validSpriteJson(file: File): Boolean =
    runCatching {
        file.isFile && file.length() in 2..MAX_SPRITE_JSON_BYTES && JsonParser.parseString(file.readText()).isJsonObject
    }.getOrDefault(false)

private fun validSpritePng(file: File): Boolean =
    runCatching {
        require(file.isFile && file.length() >= MIN_PNG_BYTES)
        DataInputStream(file.inputStream().buffered()).use { input ->
            val signature = ByteArray(PNG_SIGNATURE.size)
            input.readFully(signature)
            require(signature.contentEquals(PNG_SIGNATURE))
            require(input.readInt() == 13 && input.readInt() == IHDR)
            val width = input.readInt()
            val height = input.readInt()
            width in 1..MAX_SPRITE_DIMENSION && height in 1..MAX_SPRITE_DIMENSION
        }
    }.getOrDefault(false)

private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
private const val IHDR = 0x49484452
private const val MIN_PNG_BYTES = 33L
private const val MAX_SPRITE_JSON_BYTES = 4L * 1024 * 1024
private const val MAX_SPRITE_DIMENSION = 16_384
