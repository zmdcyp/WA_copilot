# Technical Specification

## Architecture Overview

```
┌──────────────────────────────────────────────────┐
│                  Android Device                   │
│                                                   │
│  ┌──────────┐   events   ┌─────────────────────┐ │
│  │ WhatsApp │ ────────→  │ AccessibilityService │ │
│  │ (3rd     │            │ (read + inject)      │ │
│  │  party)  │ ←───────── └──────────┬──────────┘ │
│  └──────────┘  set text             │             │
│                           ┌─────────┴────────┐    │
│                           │                  │    │
│                     ┌─────▼─────┐  ┌─────────▼─┐ │
│                     │ Template  │  │ AI Reply  │  │
│                     │ DB (Room) │  │ Engine    │  │
│                     └─────┬─────┘  └─────┬─────┘ │
│                           │              │        │
│                     ┌─────▼──────────────▼─────┐  │
│                     │     Overlay UI           │  │
│                     │   (Jetpack Compose)      │  │
│                     └──────────────────────────┘  │
└───────────────────────────────────────────────────┘
                           │
                      HTTPS│ (P1)
                           ▼
                ┌────────────────────┐
                │   Backend VPS      │
                │ n8n + PostgreSQL   │
                │ + LLM proxy       │
                └────────────────────┘
```

## Module Contracts

### 1. WhatsAppAccessibilityService

Listens to WhatsApp UI events, delegates to ChatParser and MessageInjector.

```kotlin
class WhatsAppAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        when (event.eventType) {
            TYPE_WINDOW_CONTENT_CHANGED -> handleContentChange(event)
            TYPE_WINDOW_STATE_CHANGED   -> handleWindowChange(event)
            TYPE_VIEW_TEXT_CHANGED       -> handleTextInput(event)
        }
    }
}
```

Config: `res/xml/accessibility_service_config.xml`
```xml
<accessibility-service
    xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowContentChanged|typeWindowStateChanged|typeViewTextChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:notificationTimeout="100"
    android:packageNames="com.whatsapp,com.whatsapp.w4b"
    android:canRetrieveWindowContent="true"
    android:settingsActivity="com.zanda.copilot.ui.settings.SettingsActivity"
    android:description="@string/accessibility_service_description" />
```

See `docs/ACCESSIBILITY_SERVICE.md` for node tree parsing details.

### 2. ChatParser

```kotlin
data class ParsedChat(
    val contactName: String,
    val messages: List<ParsedMessage>,
    val inputFieldNode: AccessibilityNodeInfo?
)

data class ParsedMessage(
    val text: String,
    val isIncoming: Boolean,
    val timestamp: String?,
    val senderName: String?
)

class ChatParser {
    fun parse(rootNode: AccessibilityNodeInfo): ParsedChat?
    fun extractLatestMessage(rootNode: AccessibilityNodeInfo): ParsedMessage?
    fun findInputField(rootNode: AccessibilityNodeInfo): AccessibilityNodeInfo?
    fun extractContactName(rootNode: AccessibilityNodeInfo): String?
}
```

### 3. MessageInjector

```kotlin
class MessageInjector {
    // Inject text into WhatsApp input field. Never auto-sends.
    fun injectText(inputNode: AccessibilityNodeInfo, text: String): Boolean
    // Fallback: clipboard paste if ACTION_SET_TEXT fails
    fun injectViaClipboard(context: Context, inputNode: AccessibilityNodeInfo, text: String): Boolean
}
```

### 4. OverlayManager

```kotlin
sealed interface OverlayState {
    object Hidden : OverlayState
    object Fab : OverlayState
    data class Expanded(
        val contactName: String?,
        val templates: List<ResolvedTemplate>,
        val aiSuggestions: List<ReplyCandidate>
    ) : OverlayState
}

class OverlayManager(private val context: Context) {
    fun showFab()
    fun expandPanel()
    fun collapsePanel()
    fun hide()
    fun updateContent(state: OverlayState)
}
```

WindowManager params: `TYPE_APPLICATION_OVERLAY`, `FLAG_NOT_FOCUSABLE`, `PixelFormat.TRANSLUCENT`.

### 5. Template System

See `docs/TEMPLATE_DB.md` for full schema and 40 seed templates.

```kotlin
class TemplateResolver(
    private val customerContext: CustomerContext?,
    private val contactName: String?,
    private val agentName: String
) {
    fun resolve(template: TemplateEntity): ResolvedTemplate
    // Replaces {customer_name}, {amount}, {due_date}, etc.
    // Unresolved vars become [placeholder] for manual fill
}
```

### 6. AI Reply Engine (P1)

See `docs/AI_ENGINE.md` for prompt design and LLM selection.

```kotlin
class AiReplyEngine(
    private val apiClient: AnthropicApiClient,
    private val promptBuilder: PromptBuilder
) {
    suspend fun generateReplies(
        messages: List<ParsedMessage>,
        customerContext: CustomerContext?
    ): Result<List<ReplyCandidate>>
}

data class ReplyCandidate(
    val text: String,
    val tone: Tone,        // EMPATHETIC, NEUTRAL, FIRM
    val confidence: Float
)
```

### 7. Backend API (P1)

See `docs/API_SPEC.md` for full endpoint contract.

```kotlin
interface CopilotApi {
    @GET("api/v1/customer/context")
    suspend fun getCustomerContext(@Query("phone") phone: String): Response<CustomerContextDto>

    @POST("api/v1/templates/sync")
    suspend fun syncTemplates(@Body request: TemplateSyncRequest): Response<TemplateSyncResponse>

    @POST("api/v1/copilot/reply")
    suspend fun generateReply(@Body request: CopilotReplyRequest): Response<CopilotReplyResponse>

    @POST("api/v1/copilot/log")
    suspend fun log(@Body request: CopilotLogRequest): Response<Unit>

    @GET("api/v1/config")
    suspend fun getConfig(@Query("app_version") version: String): Response<RemoteConfig>
}
```

## Data Flows

### Template Quick Reply (P0)

```
WhatsApp UI event
  → AccessibilityService.onAccessibilityEvent()
  → ChatParser.parse(rootNode) → ParsedChat
  → OverlayManager detects new chat
  → TemplateDao.getActiveTemplates()
  → TemplateResolver.resolve() → filled text
  → OverlayUI shows templates
  → Agent taps template
  → MessageInjector.injectText()
  → Text in WhatsApp input → agent manually sends
```

### AI Smart Reply (P1)

```
ChatParser detects new incoming message
  → Extract last 5 messages
  → CopilotApi.getCustomerContext(phone)
  → PromptBuilder.build(messages, context)
  → AiReplyEngine.generateReplies() → 2-3 candidates
  → OverlayUI shows AI suggestions with tone labels
  → Agent taps suggestion
  → MessageInjector.injectText()
  → Agent manually sends
```

## Error Handling

| Layer | Error | Recovery |
|-------|-------|----------|
| AccessibilityService | Node not found | Return null, show "Can't read chat" |
| AccessibilityService | WhatsApp update breaks IDs | Fallback parsing + OTA config update |
| MessageInjector | ACTION_SET_TEXT fails | Clipboard paste fallback |
| Template DB | Corrupted | Re-seed from bundled JSON |
| AI Engine | Network timeout | "AI unavailable" badge, templates still work |
| AI Engine | Bad JSON from LLM | Retry once, then skip |
| Backend API | 401 | Prompt re-auth in settings |
| Backend API | 404 customer | Templates with [placeholder] variables |

## Threading

- AccessibilityService: main thread (Android requirement)
- Node parsing: synchronous, main thread (< 50ms budget)
- Template DB: Room + Flow on IO dispatcher
- AI/Backend API: Retrofit on IO dispatcher
- Overlay UI: Compose on main thread
- Template sync: WorkManager on background
