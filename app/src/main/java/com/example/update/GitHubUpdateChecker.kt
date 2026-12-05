/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.update

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateCheckResult {
    data object Idle : UpdateCheckResult()
    data object Checking : UpdateCheckResult()
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val releaseNotes: String,
        val downloadUrl: String,
        val releasePageUrl: String
    ) : UpdateCheckResult()

    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class NoReleasesYet(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

private data class HttpResponse(val code: Int, val body: String?)

object GitHubUpdateChecker {

    private const val REPO_PATH = "cryndal-software/cryndal-pdf"
    private const val RELEASES_PAGE = "https://github.com/$REPO_PATH/releases"

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = BuildConfig.VERSION_NAME
        try {
            // 1. Check latest official release
            val latestRes = getJson("https://api.github.com/repos/$REPO_PATH/releases/latest")
            if (latestRes.code == 200 && !latestRes.body.isNullOrBlank()) {
                return@withContext evaluateReleaseJson(JSONObject(latestRes.body), currentVersion)
            }

            // 2. Fallback to all releases (handles pre-releases where /releases/latest returns 404)
            if (latestRes.code == 404) {
                val allReleases = getJson("https://api.github.com/repos/$REPO_PATH/releases?per_page=1")
                if (allReleases.code == 200 && !allReleases.body.isNullOrBlank()) {
                    val arr = JSONArray(allReleases.body)
                    if (arr.length() > 0) {
                        return@withContext evaluateReleaseJson(arr.getJSONObject(0), currentVersion)
                    }
                }

                // 3. Fallback to git tags (e.g., v1.1, v1.2) when no formal release entry exists yet
                val tagsRes = getJson("https://api.github.com/repos/$REPO_PATH/tags?per_page=1")
                if (tagsRes.code == 200 && !tagsRes.body.isNullOrBlank()) {
                    val tagsArr = JSONArray(tagsRes.body)
                    if (tagsArr.length() > 0) {
                        val tagName = tagsArr.getJSONObject(0).optString("name", "").trim()
                        return@withContext if (tagName.isNotEmpty() && isNewerVersion(tagName, currentVersion)) {
                            UpdateCheckResult.UpdateAvailable(
                                currentVersion = currentVersion,
                                latestVersion = tagName.removePrefix("v").removePrefix("V"),
                                releaseNotes = "New tag $tagName found on GitHub.",
                                downloadUrl = "$RELEASES_PAGE/tag/$tagName",
                                releasePageUrl = "$RELEASES_PAGE/tag/$tagName"
                            )
                        } else {
                            UpdateCheckResult.UpToDate(currentVersion)
                        }
                    }
                }

                return@withContext UpdateCheckResult.NoReleasesYet(currentVersion)
            }

            if (latestRes.code == 403 || latestRes.code == 429) {
                UpdateCheckResult.Error("GitHub rate limit reached. Try again later.")
            } else {
                UpdateCheckResult.Error("Could not check updates (HTTP ${latestRes.code}).")
            }
        } catch (_: Exception) {
            UpdateCheckResult.Error("Unable to reach GitHub. Check your internet connection.")
        }
    }

    private fun evaluateReleaseJson(release: JSONObject, currentVersion: String): UpdateCheckResult {
        val latestTag = release.optString("tag_name", "").trim()
        if (latestTag.isEmpty()) {
            return UpdateCheckResult.UpToDate(currentVersion)
        }
        return if (isNewerVersion(latestTag, currentVersion)) {
            val releasePage = release.optString("html_url", "").ifBlank { RELEASES_PAGE }
            var apkDownloadUrl: String? = null
            val assets = release.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkDownloadUrl = asset.optString("browser_download_url", "").ifBlank { null }
                        break
                    }
                }
            }
            UpdateCheckResult.UpdateAvailable(
                currentVersion = currentVersion,
                latestVersion = latestTag.removePrefix("v").removePrefix("V"),
                releaseNotes = release.optString("body", "").trim(),
                downloadUrl = apkDownloadUrl ?: releasePage,
                releasePageUrl = releasePage
            )
        } else {
            UpdateCheckResult.UpToDate(currentVersion)
        }
    }

    private fun getJson(urlString: String): HttpResponse {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Cryndal-PDF-Android/${BuildConfig.VERSION_NAME}")
            connectTimeout = 8000
            readTimeout = 8000
            instanceFollowRedirects = true
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }
            HttpResponse(code, text)
        } finally {
            conn.disconnect()
        }
    }

    internal fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteTag)
        val localParts = parseVersionParts(currentVersion)
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        return cleaned.split(".").map { segment ->
            segment.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }
}
