package com.zanda.copilot.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class LoginRequest(
    val username: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class LoginResponse(
    val token: String,
    val user: LoginUserDto
)

@JsonClass(generateAdapter = true)
data class LoginUserDto(
    val id: String,
    val username: String,
    @Json(name = "display_name") val displayName: String,
    val role: String
)

@JsonClass(generateAdapter = true)
data class CustomerContextDto(
    val id: String,
    val name: String,
    val phone: String,
    @Json(name = "loan_amount") val loanAmount: Long,
    val currency: String,
    @Json(name = "disbursement_date") val disbursementDate: String? = null,
    @Json(name = "due_date") val dueDate: String,
    @Json(name = "days_overdue") val daysOverdue: Int,
    @Json(name = "total_paid") val totalPaid: Long,
    @Json(name = "remaining_balance") val remainingBalance: Long,
    @Json(name = "last_payment_date") val lastPaymentDate: String? = null,
    @Json(name = "last_payment_amount") val lastPaymentAmount: Long? = null,
    @Json(name = "contact_count") val contactCount: Int,
    @Json(name = "preferred_language") val preferredLanguage: String,
    @Json(name = "reference_number") val referenceNumber: String,
    val status: String,
    @Json(name = "risk_level") val riskLevel: String,
    val notes: String? = null
)

@JsonClass(generateAdapter = true)
data class GenerateReplyRequest(
    @Json(name = "contact_name") val contactName: String,
    val phone: String? = null,
    val messages: List<ChatMessageDto>,
    @Json(name = "agent_name") val agentName: String = "Agent"
)

@JsonClass(generateAdapter = true)
data class ChatMessageDto(
    val sender: String,  // "Agent" or "Customer"
    val text: String
)

@JsonClass(generateAdapter = true)
data class AgentInfoDto(
    val id: String,
    val name: String
)

@JsonClass(generateAdapter = true)
data class GenerateReplyResponse(
    val suggestions: List<AiSuggestionDto>,
    @Json(name = "agent_used") val agentUsed: AgentInfoDto? = null,
    @Json(name = "model_used") val modelUsed: String? = null,
    @Json(name = "latency_ms") val latencyMs: Long? = null,
    @Json(name = "customer_found") val customerFound: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class AiSuggestionDto(
    val text: String,
    val tone: String,
    val language: String
)

@JsonClass(generateAdapter = true)
data class UsageEventDto(
    val event: String,
    @Json(name = "template_id") val templateId: String? = null,
    val category: String? = null,
    val tone: String? = null,
    val language: String,
    val source: String,
    @Json(name = "was_edited") val wasEdited: Boolean? = null,
    @Json(name = "latency_ms") val latencyMs: Long? = null,
    @Json(name = "customer_phone_hash") val customerPhoneHash: String,
    @Json(name = "agent_id") val agentId: String,
    val timestamp: String
)

@JsonClass(generateAdapter = true)
data class AnalyzeClipboardRequest(
    val text: String
)

@JsonClass(generateAdapter = true)
data class AnalyzeClipboardResponse(
    val suggestions: List<AiSuggestionDto>,
    @Json(name = "model_used") val modelUsed: String? = null,
    @Json(name = "latency_ms") val latencyMs: Long? = null
)

@JsonClass(generateAdapter = true)
data class ApiOkResponse(
    val ok: Boolean
)

@JsonClass(generateAdapter = true)
data class ApiErrorResponse(
    val error: String,
    val message: String? = null,
    @Json(name = "retry_after_ms") val retryAfterMs: Long? = null
)
