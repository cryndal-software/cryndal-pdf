/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.pdf

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class SignatureStore(context: Context) {
    private val file = File(context.filesDir, "saved_signature.dat")

    suspend fun saveSignature(strokes: List<List<NormalizedPoint>>) = withContext(Dispatchers.IO) {
        val encoded = strokes.joinToString(";") { stroke ->
            stroke.joinToString("|") { pt -> "${pt.x},${pt.y}" }
        }
        file.writeText(encoded)
    }

    suspend fun loadSignature(): List<List<NormalizedPoint>> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        val raw = file.readText().trim()
        if (raw.isEmpty()) return@withContext emptyList()
        raw.split(";").mapNotNull { strokeStr ->
            val pts = strokeStr.split("|").mapNotNull { ptStr ->
                val parts = ptStr.split(",")
                if (parts.size == 2) {
                    val x = parts[0].toFloatOrNull()
                    val y = parts[1].toFloatOrNull()
                    if (x != null && y != null) NormalizedPoint(x, y) else null
                } else null
            }
            if (pts.isNotEmpty()) pts else null
        }
    }

    suspend fun clearSignature() = withContext(Dispatchers.IO) {
        if (file.exists()) file.delete()
    }
}
