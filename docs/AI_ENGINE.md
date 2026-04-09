# AI Engine & Prompt Design (P1)

## 1. Overview

The AI engine takes the current chat context (last N messages + customer profile) and generates 2-3 contextual reply suggestions. It is designed for debt collection communication — tone, compliance, and cultural appropriateness are critical.

## 2. Architecture

```
ExtractedChat (from AccessibilityService)
  + CustomerContext (from Backend API)
  → PromptBuilder.build()
  → Backend VPS (n8n → LLM API)
  → Parse response → List<AiSuggestion>
  → Display in overlay
```

## 3. Model Selection

| Model | Use Case | Cost | Latency |
|---|---|---|---|
| Claude Haiku | Default — fast, cheap, good enough for templates | Low | ~1-2s |
| Claude Sonnet | Complex disputes, nuanced tone | Medium | ~3-4s |

Configurable via app settings. Default to Haiku for speed.

## 4. System Prompt

```
You are a professional debt collection communication assistant for Zanda Financials, a licensed financial services company in Pakistan. You help collection agents compose WhatsApp messages to customers.

RULES:
1. Generate exactly 3 reply suggestions, each with a different tone:
   - "polite": friendly, empathetic, relationship-preserving
   - "firm": professional, clear expectations, deadline-focused
   - "escalation": formal, consequences-focused, legal language

2. Language: Match the customer's language. If the customer writes in Roman Urdu, reply in Roman Urdu. If English, reply in English. If mixed, prefer the language used most recently.

3. Cultural sensitivity:
   - Use appropriate Islamic greetings (Assalam o Alaikum) when the customer does
   - Be respectful of financial hardship — never shame or threaten
   - Use "Janab" (Sir) as respectful address in Urdu
   - Avoid aggressive or demeaning language even in escalation tone

4. Compliance:
   - Never make false legal threats
   - Never claim authority you don't have
   - Always include the reference number when available
   - Never disclose the customer's financial details to third parties
   - Keep messages concise (under 300 characters for WhatsApp readability)

5. Format: Respond ONLY with a JSON array of 3 objects:
[
  {"text": "...", "tone": "polite", "language": "en"},
  {"text": "...", "tone": "firm", "language": "en"},
  {"text": "...", "tone": "escalation", "language": "en"}
]

No explanation, no preamble, ONLY the JSON array.
```

## 5. User Prompt Template

```
CUSTOMER PROFILE:
- Name: {customer_name}
- Loan Amount: {loan_amount}
- Disbursement Date: {disbursement_date}
- Due Date: {due_date}
- Days Overdue: {days_overdue}
- Total Paid: {total_paid}
- Remaining Balance: {remaining_balance}
- Previous Contacts: {contact_count}
- Preferred Language: {preferred_language}
- Reference: {reference_number}

AGENT: {agent_name}

RECENT CONVERSATION:
{formatted_messages}

Generate 3 reply suggestions for the agent to send next.
```

## 6. PromptBuilder

```kotlin
class PromptBuilder {

    fun build(chat: ExtractedChat, context: CustomerContext?): AiPrompt {
        val formattedMessages = chat.messages.joinToString("\n") { msg ->
            val sender = if (msg.isOutgoing) "Agent" else "Customer"
            val time = msg.timestamp?.let { " ($it)" } ?: ""
            "$sender$time: ${msg.text}"
        }

        val customerProfile = if (context != null) """
            CUSTOMER PROFILE:
            - Name: ${context.name}
            - Loan Amount: ${context.loanAmount.formatRupees()}
            - Due Date: ${context.dueDate.formatDate()}
            - Days Overdue: ${context.daysOverdue}
            - Total Paid: ${context.totalPaid.formatRupees()}
            - Remaining Balance: ${context.remainingBalance.formatRupees()}
            - Previous Contacts: ${context.contactCount}
            - Preferred Language: ${context.preferredLanguage}
            - Reference: ${context.referenceNumber}
        """.trimIndent() else "CUSTOMER PROFILE: Not available. Use contact name: ${chat.contactName}"

        val userPrompt = """
            $customerProfile

            AGENT: ${AppConfig.agentName}

            RECENT CONVERSATION:
            $formattedMessages

            Generate 3 reply suggestions for the agent to send next.
        """.trimIndent()

        return AiPrompt(
            systemPrompt = SYSTEM_PROMPT,
            messages = listOf(AiMessage(role = "user", content = userPrompt))
        )
    }
}
```

## 7. Response Parsing

```kotlin
class AiResponseParser {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val listAdapter = moshi.adapter<List<AiSuggestion>>(
        Types.newParameterizedType(List::class.java, AiSuggestion::class.java)
    )

    fun parse(rawResponse: String): List<AiSuggestion> {
        return try {
            // Strip markdown code fences if present
            val cleaned = rawResponse
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            listAdapter.fromJson(cleaned) ?: emptyList()
        } catch (e: Exception) {
            // Fallback: try to extract any JSON array
            val match = Regex("\\[.*]", RegexOption.DOT_MATCHES_ALL).find(rawResponse)
            match?.let { listAdapter.fromJson(it.value) } ?: emptyList()
        }
    }
}
```

## 8. Error Handling

| Error | Behavior |
|---|---|
| Network timeout (>5s) | Show "AI unavailable — use templates" in overlay |
| LLM returns invalid JSON | Retry once, then show error |
| No customer context | Generate replies with limited context (contact name only) |
| Empty chat (no messages) | Don't trigger AI, show templates only |
| Rate limit exceeded | Queue request, show "Generating..." with delay |

## 9. Caching

- Cache AI responses per chat contact for 5 minutes
- If user switches to another chat and comes back within 5 min, show cached suggestions
- Invalidate cache when new messages appear

## 10. Analytics (future)

Track per suggestion:
- `suggestion_generated`: tone, language, latency_ms
- `suggestion_selected`: which tone the agent chose
- `suggestion_edited`: whether agent modified before sending
- `suggestion_rejected`: agent dismissed all suggestions

This data helps tune the prompt and understand agent preferences.
