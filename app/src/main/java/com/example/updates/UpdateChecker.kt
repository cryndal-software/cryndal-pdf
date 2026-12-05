/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.updates

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val hasUpdate: Boolean,
    val latestVersion: String?,
    val latestUrl: String?,
    val error: String? = null
)

object UpdateChecker {
    private const val GITHUB_API = "https://api.github.com/repos/cryndal-software/cryndal-pdf/releases/latest"

    suspend fun checkForUpdate(context: Context): UpdateInfo {
        return withContext(Dispatchers.IO) {
            val currentVersion = try {
                val info: PackageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                info.versionName
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }

            try {
                val url = URL(GITHUB_API)
                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "Cryndal PDF")
                connection.connectTimeout = 8000
                connection.readTimeout = 8000

                if (connection.responseCode != 200) {
                    UpdateInfo(false, null, null, "Server responded with ${connection.responseCode}")
                } else {
                    val body = connection.inputStream.bufferedReader().readText()
                    connection.disconnect()

                    val tagName = extractJsonValue(body, "tag_name")
                    val htmlUrl = extractJsonValue(body, "html_url")

                    val hasUpdate = tagName != null &&
                        currentVersion != null &&
                        tagName.removePrefix("v") != currentVersion

                    UpdateInfo(hasUpdate, tagName, htmlUrl, null)
                }
            } catch (e: Exception) {
                UpdateInfo(false, null, null, e.message ?: "Unknown error")
            }
        }
    }

    private fun extractJsonValue(json: String, key: String): String? {
        val regex = "\"$key\"\\s*:\\s*\"([^\"]+)\"".toRegex()
        return regex.find(json)?.groupValues?.getOrNull(1)
    }
}
