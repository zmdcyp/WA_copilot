package com.zanda.copilot.ai

import com.zanda.copilot.data.remote.BackendApi
import com.zanda.copilot.data.remote.dto.AnalyzeClipboardRequest
import com.zanda.copilot.domain.model.AiSuggestion
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

sealed class AiResult {
    data class Success(val suggestions: List<AiSuggestion>, val latencyMs: Long) : AiResult()
    data class Error(val message: String) : AiResult()
    data object Loading : AiResult()
}

@Singleton
class AiReplyEngine @Inject constructor(
    private val api: BackendApi
) {
    suspend fun analyzeClipboard(text: String): AiResult {
        if (text.isBlank()) {
            return AiResult.Error("Clipboard is empty")
        }

        return try {
            val response = api.analyzeClipboard(AnalyzeClipboardRequest(text))
            if (response.isSuccessful) {
                val body = response.body()
                val suggestions = body?.suggestions?.map { dto ->
                    AiSuggestion(text = dto.text, tone = dto.tone, language = dto.language)
                } ?: emptyList()

                if (suggestions.isNotEmpty()) {
                    AiResult.Success(
                        suggestions = suggestions,
                        latencyMs = body?.latencyMs ?: 0
                    )
                } else {
                    AiResult.Error("No suggestions generated")
                }
            } else {
                when (response.code()) {
                    401 -> AiResult.Error("Not logged in — check Settings")
                    429 -> AiResult.Error("Rate limited — please wait")
                    else -> AiResult.Error("API error: ${response.code()}")
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Clipboard analysis failed")
            AiResult.Error("Network error: ${e.message}")
        }
    }
}
