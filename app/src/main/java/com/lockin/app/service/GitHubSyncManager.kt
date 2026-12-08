package com.lockin.app.service

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class GitHubRepoDto(
    val name: String = "",
    val description: String? = null,
    val language: String? = null,
    @SerialName("stargazers_count") val stars: Int = 0,
    val size: Int = 0,
    val fork: Boolean = false,
    val topics: List<String> = emptyList(),
    @SerialName("pushed_at") val pushedAt: String = ""
)

data class GitHubSyncResult(
    val username: String,
    val publicRepoCount: Int,
    val verifiedTechRepoCount: Int,
    val totalStars: Int,
    val matchedRepos: List<String>,
    val summary: String
)

class GitHubSyncManager(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val techKeywords = setOf(
        "kalman", "opencv", "vision", "cv", "ros", "ros2", "slam", "imu", "drone",
        "autonomy", "autonomous", "control", "pid", "embedded", "stm32", "esp32",
        "robotics", "robot", "lidar", "sensor", "fusion", "pytorch", "ai", "ml",
        "cpp", "c++", "python", "rtos", "arduino", "webots", "gazebo"
    )

    suspend fun syncUserRepos(username: String, token: String = ""): Result<GitHubSyncResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUser = username.trim()
                require(cleanUser.isNotBlank()) { "Username GitHub tidak boleh kosong." }

                val reqBuilder = Request.Builder()
                    .url("https://api.github.com/users/$cleanUser/repos?per_page=100&sort=updated")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "LockIn-OS-Android")

                if (token.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer ${token.trim()}")
                }

                okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("GitHub HTTP ${resp.code}: periksa username atau koneksi internet.")
                    }
                    val body = resp.body?.string() ?: error("Respons GitHub kosong.")
                    evaluateReposJson(cleanUser, body)
                }
            }
        }

    fun evaluateReposJson(username: String, body: String): GitHubSyncResult {
        val repos = json.decodeFromString<List<GitHubRepoDto>>(body)
        val nonForkSubstantial = repos.filter { !it.fork && it.size >= 5 }
        val matched = nonForkSubstantial.filter { r ->
            val blob = "${r.name} ${r.description.orEmpty()} ${r.language.orEmpty()} ${r.topics.joinToString(" ")}".lowercase()
            techKeywords.any { kw -> kw in blob }
        }
        val totalStars = nonForkSubstantial.sumOf { it.stars }
        val summary = if (matched.isEmpty()) {
            "$username: ${nonForkSubstantial.size} repo aktif, belum ada repo bertema Perception/Autonomy/Robotics."
        } else {
            "$username: ${matched.size} repo relevan (${matched.take(3).joinToString { it.name }}), $totalStars stars."
        }
        return GitHubSyncResult(
            username = username,
            publicRepoCount = nonForkSubstantial.size,
            verifiedTechRepoCount = matched.size,
            totalStars = totalStars,
            matchedRepos = matched.map { it.name },
            summary = summary
        )
    }
}
