/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.example.update

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubReleaseAsset(
    @Json(name = "name") val name: String = "",
    @Json(name = "browser_download_url") val browserDownloadUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseResponse(
    @Json(name = "tag_name") val tagName: String = "",
    @Json(name = "name") val name: String? = null,
    @Json(name = "body") val body: String? = null,
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "published_at") val publishedAt: String? = null,
    @Json(name = "assets") val assets: List<GitHubReleaseAsset> = emptyList()
)

interface GitHubReleasesApi {
    @Headers(
        "Accept: application/vnd.github+json",
        "User-Agent: Cryndal-PDF-Android"
    )
    @GET("repos/cryndal-software/cryndal-pdf/releases/latest")
    suspend fun getLatestRelease(): GitHubReleaseResponse
}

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

object GitHubUpdateChecker {

    private val api: GitHubReleasesApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubReleasesApi::class.java)
    }

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = BuildConfig.VERSION_NAME
        try {
            val release = api.getLatestRelease()
            val latestTag = release.tagName.trim()
            if (latestTag.isEmpty()) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }
            if (isNewerVersion(latestTag, currentVersion)) {
                val apkAsset = release.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true)
                }
                val releasePage = release.htmlUrl.ifBlank {
                    "https://github.com/cryndal-software/cryndal-pdf/releases"
                }
                val downloadUrl = apkAsset?.browserDownloadUrl?.ifBlank { releasePage } ?: releasePage
                UpdateCheckResult.UpdateAvailable(
                    currentVersion = currentVersion,
                    latestVersion = latestTag.removePrefix("v").removePrefix("V"),
                    releaseNotes = release.body?.trim().orEmpty(),
                    downloadUrl = downloadUrl,
                    releasePageUrl = releasePage
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (e: HttpException) {
            if (e.code() == 404) {
                UpdateCheckResult.NoReleasesYet(currentVersion)
            } else {
                UpdateCheckResult.Error("GitHub returned HTTP ${e.code()}.")
            }
        } catch (_: Exception) {
            UpdateCheckResult.Error("Unable to reach GitHub. Check your internet connection.")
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
