package com.passion.knownow.data.network

import org.json.JSONArray
import org.json.JSONObject
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface GitHubApi {
    @GET("repos/{owner}/{repo}")
    suspend fun repoRaw(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
    ): String

    @GET("repos/{owner}/{repo}/branches")
    suspend fun branchesRaw(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
    ): String
}

data class BranchDto(val name: String, val sha: String)

fun parseBranches(json: String): List<BranchDto> {
    val arr = JSONArray(json)
    val out = mutableListOf<BranchDto>()
    for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val commit = o.getJSONObject("commit")
        out += BranchDto(o.getString("name"), commit.getString("sha"))
    }
    return out
}

fun parseDefaultBranch(json: String): String? = runCatching {
    JSONObject(json).optString("default_branch").takeIf { it.isNotBlank() }
}.getOrNull()

/** A documentation family branch, in the order the upstream catalogue lists them. */
data class ReleaseFamily(val branch: String, val label: String)

/**
 * The upstream `llms.txt` is the canonical source for which branches are real documentation
 * releases. Its "Family-to-branch mapping" lists product families newest first and separates
 * them from release-notes branches such as `mobile`, `store` and `other`.
 */
data class ReleaseCatalogue(
    val families: List<ReleaseFamily>,
    val latestBranch: String,
)

private val familyLine = Regex(
    """^\s*-\s*"([^"]+)"\s*:\s*"[^"]+"\s*--\s*(.+?)\s*$""",
)
private val latestLine = Regex(
    """^\s*-\s*"([^"]+)"\s+is the latest release\b""",
    RegexOption.IGNORE_CASE,
)

/** Returns null when the text is not the catalogue format, so callers can fall back. */
fun parseReleaseCatalogue(text: String): ReleaseCatalogue? {
    val families = mutableListOf<ReleaseFamily>()
    var latest: String? = null
    text.lineSequence().forEach { line ->
        latestLine.find(line)?.let { latest = it.groupValues[1] }
        familyLine.find(line)?.let { match ->
            val branch = match.groupValues[1]
            val label = match.groupValues[2].trim()
            if (label.contains("family", ignoreCase = true) &&
                families.none { it.branch == branch }
            ) {
                families += ReleaseFamily(branch, label)
            }
        }
    }
    if (families.isEmpty()) return null
    val latestBranch = latest
        ?.takeIf { name -> families.any { it.branch == name } }
        ?: families.first().branch
    return ReleaseCatalogue(families = families, latestBranch = latestBranch)
}
