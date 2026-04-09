package com.zanda.copilot.data.repository

import com.zanda.copilot.data.remote.BackendApi
import com.zanda.copilot.domain.model.CustomerContext
import com.zanda.copilot.domain.repository.CustomerRepository
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CustomerRepositoryImpl @Inject constructor(
    private val api: BackendApi
) : CustomerRepository {

    override suspend fun getCustomerContext(phone: String): Result<CustomerContext> {
        return try {
            val response = api.getCustomerContext(phone)
            if (response.isSuccessful) {
                val dto = response.body() ?: return Result.failure(Exception("Empty response"))
                Result.success(
                    CustomerContext(
                        id = dto.id,
                        name = dto.name,
                        phone = dto.phone,
                        loanAmount = dto.loanAmount,
                        currency = dto.currency,
                        dueDate = dto.dueDate,
                        daysOverdue = dto.daysOverdue,
                        totalPaid = dto.totalPaid,
                        remainingBalance = dto.remainingBalance,
                        lastPaymentDate = dto.lastPaymentDate,
                        lastPaymentAmount = dto.lastPaymentAmount,
                        contactCount = dto.contactCount,
                        preferredLanguage = dto.preferredLanguage,
                        referenceNumber = dto.referenceNumber,
                        status = dto.status,
                        riskLevel = dto.riskLevel,
                        notes = dto.notes
                    )
                )
            } else {
                Result.failure(Exception("API error: ${response.code()}"))
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to fetch customer context for $phone")
            Result.failure(e)
        }
    }
}
