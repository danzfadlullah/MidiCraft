package com.example.update

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        return when {
            preRelease == null && other.preRelease == null -> 0
            preRelease == null -> 1 // Stable > pre-release
            other.preRelease == null -> -1
            else -> preRelease.compareTo(other.preRelease, ignoreCase = true)
        }
    }
}

object GitHubReleaseParser {

    @JsonClass(generateAdapter = false)
    internal data class ApiReleaseDto(
        val tag_name: String? = null,
        val name: String? = null,
        val body: String? = null,
        val html_url: String? = null,
        val published_at: String? = null,
        val draft: Boolean? = null,
        val prerelease: Boolean? = null,
        val assets: List<ApiAssetDto>? = null,
    )

    @JsonClass(generateAdapter = false)
    internal data class ApiAssetDto(
        val name: String? = null,
        val browser_download_url: String? = null,
        val size: Long? = null,
    )

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val listType by lazy {
        Types.newParameterizedType(List::class.java, ApiReleaseDto::class.java)
    }

    private val repoSlugRegex = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private val semVerRegex = Regex("""^[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?""")

    fun normalizeRepoSlug(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val cleaned = trimmed
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removePrefix("git@github.com:")
            .removeSuffix(".git")
            .trim('/')
        val parts = cleaned.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val slug = "${parts[0]}/${parts[1]}"
        return slug.takeIf { repoSlugRegex.matches(it) }
    }

    fun parseSemVer(versionOrTag: String): SemVer? {
        val trimmed = versionOrTag.trim()
        val match = semVerRegex.find(trimmed) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        val patch = match.groupValues[3].toIntOrNull() ?: 0
        val pre = match.groupValues[4].takeIf { it.isNotBlank() }
        return SemVer(major, minor, patch, pre)
    }

    fun isNewerRelease(
        currentVersionName: String,
        candidate: GitHubReleaseInfo,
        lastInstalledPrereleaseAt: String = "",
    ): Boolean {
        val currentSemVer = parseSemVer(currentVersionName)
        val candidateSemVer = parseSemVer(candidate.tagName)
        if (currentSemVer != null && candidateSemVer != null) {
            return candidateSemVer > currentSemVer
        }
        // Rolling prerelease tags such as "latest-main"
        if (candidate.isPrerelease && candidate.publishedAt.isNotBlank()) {
            return candidate.publishedAt != lastInstalledPrereleaseAt
        }
        return false
    }

    fun parseReleasesJson(
        json: String,
        includePrereleases: Boolean,
    ): List<GitHubReleaseInfo> {
        val adapter = moshi.adapter<List<ApiReleaseDto>>(listType)
        val dtos = adapter.fromJson(json).orEmpty()
        return dtos.mapNotNull { dto ->
            if (dto.draft == true) return@mapNotNull null
            val isPre = dto.prerelease == true
            if (isPre && !includePrereleases) return@mapNotNull null

            val tag = dto.tag_name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val apkAsset = selectBestApkAsset(dto.assets.orEmpty()) ?: return@mapNotNull null
            val url = apkAsset.browser_download_url?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null

            GitHubReleaseInfo(
                tagName = tag,
                releaseName = dto.name?.trim()?.ifBlank { tag } ?: tag,
                body = dto.body?.trim().orEmpty(),
                htmlUrl = dto.html_url?.trim().orEmpty(),
                publishedAt = dto.published_at?.trim().orEmpty(),
                isPrerelease = isPre,
                apkAssetName = apkAsset.name?.trim().orEmpty(),
                apkDownloadUrl = url,
                apkSizeBytes = (apkAsset.size ?: 0L).coerceAtLeast(0L),
            )
        }
    }

    fun selectBestUpdate(
        releases: List<GitHubReleaseInfo>,
        currentVersionName: String,
        lastInstalledPrereleaseAt: String = "",
    ): GitHubReleaseInfo? {
        // Prefer highest semantic version stable release first; otherwise newest prerelease
        val semVerCandidates = releases
            .mapNotNull { rel -> parseSemVer(rel.tagName)?.let { ver -> ver to rel } }
            .sortedByDescending { it.first }
            .map { it.second }

        val topSemVer = semVerCandidates.firstOrNull()
        if (topSemVer != null && isNewerRelease(currentVersionName, topSemVer, lastInstalledPrereleaseAt)) {
            return topSemVer
        }

        val prereleaseCandidate = releases.firstOrNull { it.isPrerelease && parseSemVer(it.tagName) == null }
        if (prereleaseCandidate != null && isNewerRelease(currentVersionName, prereleaseCandidate, lastInstalledPrereleaseAt)) {
            return prereleaseCandidate
        }
        return null
    }

    internal fun selectBestApkAsset(assets: List<ApiAssetDto>): ApiAssetDto? {
        val apkAssets = assets.filter {
            val name = it.name?.lowercase().orEmpty()
            val url = it.browser_download_url.orEmpty()
            name.endsWith(".apk") && url.isNotBlank()
        }
        if (apkAssets.isEmpty()) return null
        return apkAssets.firstOrNull {
            val n = it.name.orEmpty().lowercase()
            n.contains("release") && !n.contains("unsigned")
        } ?: apkAssets.firstOrNull {
            !it.name.orEmpty().lowercase().contains("unsigned")
        } ?: apkAssets.first()
    }
}
