package com.zanda.copilot.util

import com.zanda.copilot.domain.model.AgentConfig
import com.zanda.copilot.domain.model.CustomerContext

object VariableResolver {

    fun resolve(
        template: String,
        customerContext: CustomerContext?,
        agentConfig: AgentConfig
    ): String {
        var result = template
        val vars = mapOf(
            "{customer_name}" to (customerContext?.name ?: "Customer"),
            "{amount}" to (customerContext?.loanAmount?.formatRupees() ?: "[amount]"),
            "{due_date}" to (customerContext?.dueDate ?: "[due_date]"),
            "{days_overdue}" to (customerContext?.daysOverdue?.toString() ?: "[days]"),
            "{agent_name}" to agentConfig.agentName,
            "{company_name}" to agentConfig.companyName,
            "{reference_number}" to (customerContext?.referenceNumber ?: "[ref]"),
            "{remaining_balance}" to (customerContext?.remainingBalance?.formatRupees() ?: "[balance]"),
            "{partial_amount}" to (customerContext?.lastPaymentAmount?.formatRupees() ?: "[partial]"),
            "{payment_date}" to (customerContext?.lastPaymentDate ?: "[date]"),
        )
        vars.forEach { (key, value) -> result = result.replace(key, value) }
        return result
    }

    private fun Long.formatRupees(): String = "₨${String.format("%,d", this)}"
}
