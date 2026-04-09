package com.zanda.copilot.domain.model

data class AiSuggestion(
    val text: String,
    val tone: String,   // "polite", "firm", "escalation"
    val language: String // "en", "ur"
)
