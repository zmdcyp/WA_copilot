package com.zanda.copilot.domain.model

data class ChatMessage(
    val text: String,
    val isOutgoing: Boolean,
    val timestamp: String?,
    val senderName: String?
)
