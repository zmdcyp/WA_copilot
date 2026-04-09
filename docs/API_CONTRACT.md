# Backend API Contract

## Base URL

```
Production: https://api.zanda.pk/api/v1
Development: https://dev.zanda.pk/api/v1
```

## Authentication

All requests include:
```
Authorization: Bearer {api_token}
X-Agent-Id: {agent_id}
```

Token stored in Android EncryptedSharedPreferences.

---

## Endpoints

### 1. GET /customer/{phone}

Fetch customer context by phone number. Phone number is extracted from WhatsApp contact info or matched from the contact name.

**Request**:
```
GET /customer/+923001234567
Authorization: Bearer xxx
```

**Response 200**:
```json
{
  "id": "cust_abc123",
  "name": "Ahmed Khan",
  "phone": "+923001234567",
  "loan_amount": 45000,
  "currency": "PKR",
  "disbursement_date": "2025-12-01",
  "due_date": "2026-03-15",
  "days_overdue": 24,
  "total_paid": 22500,
  "remaining_balance": 22500,
  "last_payment_date": "2026-02-20",
  "last_payment_amount": 10000,
  "contact_count": 3,
  "preferred_language": "ur",
  "reference_number": "ZF-2026-00451",
  "status": "overdue",
  "risk_level": "medium",
  "notes": "Customer requested extension last contact"
}
```

**Response 404**:
```json
{
  "error": "customer_not_found",
  "message": "No customer found with this phone number"
}
```

### 2. POST /ai/generate-reply

Send chat context to LLM via n8n middleware.

**Request**:
```json
{
  "system_prompt": "You are a professional debt collection...",
  "messages": [
    {"role": "user", "content": "CUSTOMER PROFILE:\n- Name: Ahmed Khan\n..."}
  ],
  "model": "claude-haiku",
  "max_tokens": 600,
  "temperature": 0.3
}
```

**Response 200**:
```json
{
  "suggestions": [
    {
      "text": "Assalam o Alaikum Ahmed bhai, main Bilal Zanda Financials se...",
      "tone": "polite",
      "language": "ur"
    },
    {
      "text": "Janab Ahmed Khan, aap ki ₨45,000 ki payment 24 din late hai...",
      "tone": "firm",
      "language": "ur"
    },
    {
      "text": "Janab Ahmed Khan, bawajoood kai yaad dehaniyon ke...",
      "tone": "escalation",
      "language": "ur"
    }
  ],
  "model_used": "claude-3-5-haiku-20241022",
  "latency_ms": 1823
}
```

**Response 429** (rate limited):
```json
{
  "error": "rate_limited",
  "retry_after_ms": 5000
}
```

**Response 500**:
```json
{
  "error": "llm_error",
  "message": "LLM service unavailable"
}
```

### 3. GET /templates/sync

Sync templates from server (future feature for centralized template management).

**Request**:
```
GET /templates/sync?since=2026-04-01T00:00:00Z
Authorization: Bearer xxx
```

**Response 200**:
```json
{
  "templates": [
    {
      "id": "tpl_001",
      "category": "FIRST_REMIND",
      "title": "Polite first reminder",
      "body_en": "Dear {customer_name}, this is a friendly reminder...",
      "body_ur": "Janab {customer_name}, ye aik yaad dehani hai...",
      "variables": ["customer_name", "amount", "due_date", "agent_name", "company_name"],
      "sort_order": 1,
      "is_active": true,
      "updated_at": "2026-04-05T10:30:00Z"
    }
  ],
  "deleted_ids": ["tpl_old_001"],
  "server_time": "2026-04-08T12:00:00Z"
}
```

### 4. POST /analytics/template-usage

Track which templates/suggestions agents use.

**Request**:
```json
{
  "event": "template_used",
  "template_id": "tpl_001",
  "category": "FIRST_REMIND",
  "language": "en",
  "source": "template",
  "customer_phone_hash": "sha256_abc...",
  "agent_id": "agent_bilal",
  "timestamp": "2026-04-08T14:30:00Z"
}
```

For AI suggestions:
```json
{
  "event": "ai_suggestion_used",
  "tone": "polite",
  "language": "ur",
  "source": "ai",
  "was_edited": false,
  "latency_ms": 1823,
  "customer_phone_hash": "sha256_abc...",
  "agent_id": "agent_bilal",
  "timestamp": "2026-04-08T14:30:00Z"
}
```

**Response 201**: `{ "ok": true }`

---

## Retrofit Interface

```kotlin
interface BackendApi {

    @GET("customer/{phone}")
    suspend fun getCustomerContext(
        @Path("phone") phone: String
    ): Response<CustomerContext>

    @POST("ai/generate-reply")
    suspend fun generateReply(
        @Body request: GenerateReplyRequest
    ): Response<GenerateReplyResponse>

    @GET("templates/sync")
    suspend fun syncTemplates(
        @Query("since") since: String? = null
    ): Response<TemplateSyncResponse>

    @POST("analytics/template-usage")
    suspend fun trackUsage(
        @Body event: UsageEvent
    ): Response<Unit>
}
```

## Kotlin Data Classes

```kotlin
data class CustomerContext(
    val id: String,
    val name: String,
    val phone: String,
    @Json(name = "loan_amount") val loanAmount: Long,
    val currency: String,
    @Json(name = "disbursement_date") val disbursementDate: String,
    @Json(name = "due_date") val dueDate: String,
    @Json(name = "days_overdue") val daysOverdue: Int,
    @Json(name = "total_paid") val totalPaid: Long,
    @Json(name = "remaining_balance") val remainingBalance: Long,
    @Json(name = "last_payment_date") val lastPaymentDate: String?,
    @Json(name = "last_payment_amount") val lastPaymentAmount: Long?,
    @Json(name = "contact_count") val contactCount: Int,
    @Json(name = "preferred_language") val preferredLanguage: String,
    @Json(name = "reference_number") val referenceNumber: String,
    val status: String,
    @Json(name = "risk_level") val riskLevel: String,
    val notes: String?
)

data class GenerateReplyRequest(
    @Json(name = "system_prompt") val systemPrompt: String,
    val messages: List<AiMessage>,
    val model: String = "claude-haiku",
    @Json(name = "max_tokens") val maxTokens: Int = 600,
    val temperature: Double = 0.3
)

data class AiMessage(
    val role: String,
    val content: String
)

data class GenerateReplyResponse(
    val suggestions: List<AiSuggestion>,
    @Json(name = "model_used") val modelUsed: String,
    @Json(name = "latency_ms") val latencyMs: Long
)

data class AiSuggestion(
    val text: String,
    val tone: String,
    val language: String
)

data class UsageEvent(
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
```

## Network Module (Hilt)

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(
        @ApplicationContext context: Context
    ): OkHttpClient {
        val prefs = EncryptedSharedPreferences.create(
            context, "copilot_secure", MasterKey.Builder(context).build(),
            PrefKeyEncryptionScheme.AES256_SIV,
            PrefValueEncryptionScheme.AES256_GCM
        )
        return OkHttpClient.Builder()
            .addInterceptor { chain ->
                val token = prefs.getString("api_token", "") ?: ""
                val agentId = prefs.getString("agent_id", "") ?: ""
                chain.proceed(chain.request().newBuilder()
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("X-Agent-Id", agentId)
                    .build())
            }
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.BACKEND_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(
                Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            ))
            .build()
    }

    @Provides
    @Singleton
    fun provideBackendApi(retrofit: Retrofit): BackendApi {
        return retrofit.create(BackendApi::class.java)
    }
}
```
