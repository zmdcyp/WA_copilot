package com.zanda.copilot.domain.repository

import com.zanda.copilot.domain.model.CustomerContext

interface CustomerRepository {
    suspend fun getCustomerContext(phone: String): Result<CustomerContext>
}
