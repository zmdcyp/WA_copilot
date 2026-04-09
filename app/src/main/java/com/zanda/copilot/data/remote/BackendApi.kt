package com.zanda.copilot.data.remote

import com.zanda.copilot.data.remote.dto.AnalyzeClipboardRequest
import com.zanda.copilot.data.remote.dto.AnalyzeClipboardResponse
import com.zanda.copilot.data.remote.dto.ApiOkResponse
import com.zanda.copilot.data.remote.dto.CustomerContextDto
import com.zanda.copilot.data.remote.dto.GenerateReplyRequest
import com.zanda.copilot.data.remote.dto.GenerateReplyResponse
import com.zanda.copilot.data.remote.dto.LoginRequest
import com.zanda.copilot.data.remote.dto.LoginResponse
import com.zanda.copilot.data.remote.dto.UsageEventDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface BackendApi {

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @GET("customer/{phone}")
    suspend fun getCustomerContext(
        @Path("phone") phone: String
    ): Response<CustomerContextDto>

    @POST("ai/generate-reply")
    suspend fun generateReply(
        @Body request: GenerateReplyRequest
    ): Response<GenerateReplyResponse>

    @POST("ai/analyze-clipboard")
    suspend fun analyzeClipboard(
        @Body request: AnalyzeClipboardRequest
    ): Response<AnalyzeClipboardResponse>

    @POST("analytics/template-usage")
    suspend fun trackUsage(
        @Body event: UsageEventDto
    ): Response<ApiOkResponse>
}
