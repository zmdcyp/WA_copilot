# WhatsApp Co-Pilot for Android

## Project Overview

Android app that serves as a co-pilot for customer service employees using WhatsApp. It reads WhatsApp chat content via Android AccessibilityService, provides template-based quick replies and AI-powered reply suggestions through a floating overlay UI.

## Business Context

- **Company**: Zanda Financials — fintech & debt collection business in Pakistan
- **Users**: Pakistani customer service employees communicating with borrowers via WhatsApp
- **Languages**: English, Roman Urdu (Urdu written in Latin script)
- **Use cases**: Payment reminders, overdue follow-ups, repayment confirmations, dispute handling

## Tech Stack

- **Language**: Kotlin (minSdk 26, targetSdk 34)
- **Build**: Gradle with Kotlin DSL
- **Architecture**: MVVM + Clean Architecture
- **DI**: Hilt
- **Local DB**: Room (SQLite)
- **Networking**: Retrofit + OkHttp + Moshi
- **Async**: Kotlin Coroutines + Flow
- **UI**: Jetpack Compose for Overlay UI (rendered via ComposeView in WindowManager)

## Project Structure

```
app/src/main/java/com/zanda/copilot/
├── di/                          # Hilt modules
├── data/
│   ├── local/                   # Room DB, DAOs, entities
│   ├── remote/                  # Retrofit API, DTOs
│   └── repository/              # Repository implementations
├── domain/
│   ├── model/                   # Domain models
│   ├── repository/              # Repository interfaces
│   └── usecase/                 # Use cases
├── service/
│   ├── WhatsAppAccessibilityService.kt   # Core accessibility service
│   ├── ChatParser.kt                      # Parse WhatsApp node tree
│   └── MessageInjector.kt                 # Inject text into WhatsApp input
├── ui/
│   ├── overlay/                 # Floating overlay UI (Compose)
│   │   ├── OverlayManager.kt
│   │   ├── OverlayContent.kt
│   │   ├── SuggestionPanel.kt
│   │   └── TemplatePicker.kt
│   └── settings/                # In-app settings activity
├── ai/
│   ├── AiReplyEngine.kt        # LLM API client
│   ├── PromptBuilder.kt        # Build context-aware prompts
│   └── ReplyCandidate.kt       # AI reply data class
└── util/
    ├── WhatsAppNodeIds.kt       # WhatsApp resource ID constants
    └── LanguageDetector.kt      # Detect EN vs Roman Urdu
```

## Key Design Decisions

1. **AccessibilityService is the foundation** — everything depends on reliably reading WhatsApp's node tree and injecting text. Build and stabilize this first.
2. **Overlay uses Jetpack Compose** — rendered via `ComposeView` attached to `WindowManager` with `TYPE_APPLICATION_OVERLAY`.
3. **Offline-first for templates** — Template DB is local Room SQLite. Templates sync from backend but work fully offline.
4. **AI replies are optional** — App must be fully functional with templates alone (P0). AI features gracefully degrade when network unavailable.
5. **WhatsApp version resilience** — Node parsing uses multiple fallback strategies (resourceId → content-desc → node hierarchy path).

## Coding Conventions

- All code in Kotlin, no Java
- Use `sealed class` or `sealed interface` for state modeling
- Repository pattern: interface in `domain/`, implementation in `data/`
- All async operations via `suspend fun` or `Flow`
- Error handling: `Result<T>` wrapper, never throw from repository layer
- Logging: Timber with tag = class name
- String resources for all user-facing text
- Comments in English

## Implementation Order

### Phase 0 (P0): Foundation + Templates
1. Project setup (Gradle, Hilt, Room)
2. `WhatsAppAccessibilityService` — register, capture events, parse node tree
3. `ChatParser` — extract sender name, message text, timestamp from nodes
4. `MessageInjector` — find input field node, set text, optionally click send
5. `OverlayManager` — floating window lifecycle (show/hide/position)
6. `TemplatePicker` — display categorized templates, one-tap inject
7. Template Room DB + seed data

### Phase 1 (P1): AI Smart Replies
8. `AiReplyEngine` — call LLM API with chat context
9. `PromptBuilder` — construct prompt with customer info + conversation history
10. `SuggestionPanel` — show 2-3 AI-generated reply options
11. Backend API integration — fetch customer context

## Android Permissions Required

```xml
<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
<uses-permission android:name="android.permission.INTERNET" />

<service
    android:name=".service.WhatsAppAccessibilityService"
    android:exported="false"
    android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
    <intent-filter>
        <action android:name="android.accessibilityservice.AccessibilityService" />
    </intent-filter>
    <meta-data
        android:name="android.accessibilityservice"
        android:resource="@xml/accessibility_service_config" />
</service>
```

## Reference Docs

Read these before implementing each module:
- `docs/PDD.md` — Product design, user flows, UI specs
- `docs/TECHNICAL_SPEC.md` — Technical architecture and module contracts
- `docs/ACCESSIBILITY_SERVICE.md` — WhatsApp node tree parsing details
- `docs/TEMPLATE_DB.md` — Template schema and seed data
- `docs/AI_ENGINE.md` — LLM integration and prompt design
- `docs/API_SPEC.md` — Backend API contract
