package com.zanda.copilot.domain.model

data class CustomerContext(
    val id: String,
    val name: String,
    val phone: String,
    val loanAmount: Long,
    val currency: String,
    val dueDate: String,
    val daysOverdue: Int,
    val totalPaid: Long,
    val remainingBalance: Long,
    val lastPaymentDate: String?,
    val lastPaymentAmount: Long?,
    val contactCount: Int,
    val preferredLanguage: String,
    val referenceNumber: String,
    val status: String,
    val riskLevel: String,
    val notes: String?
)
