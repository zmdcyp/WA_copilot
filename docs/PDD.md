# Product Design Document — WhatsApp Co-pilot

## 1. Executive Summary

WhatsApp Co-pilot is an Android application that runs alongside WhatsApp to assist Zanda Financials' debt collection employees with customer communication. It uses Android AccessibilityService to read incoming WhatsApp messages in real-time and provides employees with quick template replies (P0) and AI-generated contextual responses (P1) through a floating overlay panel.

The app does NOT replace WhatsApp or act as a separate messaging client — it augments the existing WhatsApp experience by adding an intelligent suggestion layer on top.

## 2. Problem Statement

Zanda Financials' collection agents in Pakistan handle dozens of WhatsApp conversations daily across English and Roman Urdu. Current pain points:

- **Slow response time**: Agents manually type repetitive messages (payment reminders, follow-ups, escalation warnings)
- **Inconsistent messaging**: Different agents use different tones and wordings, some too aggressive, some too soft
- **No context awareness**: Agents switch between WhatsApp and internal systems to look up customer details
- **Language friction**: Agents need to compose messages in both English and Roman Urdu depending on the customer
- **No quality control**: Management has no visibility into communication quality or template adherence

## 3. Target Users

### Primary: Collection Agents
- 10-30 agents based in Pakistan
- Moderate smartphone literacy, mid-range Android phones
- Communicate via WhatsApp throughout the workday
- Need: speed, consistency, easy access to approved messaging

### Secondary: Operations Manager
- Manages template library and agent performance
- Needs: template CRUD, usage analytics, configuration

## 4. Core User Flows

### Flow 1: Template Quick Reply (P0)

```
Agent opens WhatsApp chat with customer
  → Co-pilot detects active chat via AccessibilityService
  → Floating FAB appears on screen
  → Agent taps FAB → overlay expands
  → Shows categorized templates for the conversation stage
  → Agent selects language (EN / Roman Urdu)
  → Agent taps a template
  → Variables auto-filled ({customer_name}, {amount}, etc.)
  → Text injected into WhatsApp input field
  → Agent reviews and hits Send
```

### Flow 2: AI Smart Reply (P1)

```
Agent opens WhatsApp chat with customer
  → Co-pilot reads last 5-10 messages
  → Fetches customer context from backend (loan details, overdue status)
  → Sends context + messages to LLM API
  → Receives 2-3 suggested replies (polite / firm / escalation)
  → Overlay shows AI suggestions alongside templates
  → Agent taps preferred suggestion
  → Text injected into WhatsApp input field
  → Agent reviews, optionally edits, and hits Send
```

### Flow 3: Template Management

```
Ops Manager opens Co-pilot app
  → Navigates to Template Manager
  → Can: add / edit / delete / reorder templates
  → Each template: category, EN text, Roman Urdu text, variables
  → Changes apply immediately to all agent devices (future: via backend sync)
```

## 5. Feature Specifications

### 5.1 AccessibilityService — WhatsApp Reader (P0)

What it does:
- Monitors WhatsApp UI changes via AccessibilityService
- Detects when user is on a chat screen (vs contact list, settings)
- Extracts: contact name, last N messages (text + sender), input field reference
- Passes extracted data to overlay and AI engine

Detection logic:
- WhatsApp packages: `com.whatsapp`, `com.whatsapp.w4b`
- Chat screen: presence of message list + input field (by resource ID)
- Messages: iterate child nodes, extract text, identify incoming vs outgoing

Robustness:
- Multi-strategy parsing (resourceId → className → hierarchy → bounds)
- Handle WhatsApp version changes via remote config for resource IDs
- Debounce rapid events (300ms)
- Detect WhatsApp leaving foreground and auto-pause

Full implementation details: see `ACCESSIBILITY_SERVICE.md`

### 5.2 Floating Overlay UI (P0)

**Collapsed**: 48dp circular FAB, right-edge, vertically draggable
**Expanded**: 280dp wide panel with header, tabs, suggestion cards

Behavior:
- Auto-appears when WhatsApp chat detected
- Auto-collapses after injection (1s delay)
- Double-tap FAB to hide for current chat
- Long-press FAB for settings

Full design spec: see `OVERLAY_UI.md`

### 5.3 Template System (P0)

9 categories mapped to collection stages:
FIRST_REMIND, FOLLOW_UP, OVERDUE_WARN, PAY_CONFIRM, PAY_PARTIAL, ESCALATE, PTP, DISPUTE, GENERAL

Each template has:
- EN and Roman Urdu variants
- Variable placeholders: {customer_name}, {amount}, {due_date}, {days_overdue}, {agent_name}, {company_name}, {reference_number}, etc.
- Category, sort order, active flag

Variables resolved at injection time from customer context (backend) and agent config (local).

Full schema and seed data: see `TEMPLATE_DB.md`

### 5.4 AI Smart Reply (P1)

Input: last 5-10 messages + customer profile (name, loan amount, days overdue, payment history, language)
Output: 3 suggestions with tones — polite, firm, escalation

Model: Claude Haiku (default) or Sonnet (configurable)
Routed through n8n middleware on existing backend VPS
Max tokens: 200 per suggestion, temperature: 0.3

Full prompt design: see `AI_ENGINE.md`

### 5.5 Admin / Settings Screen

- Template Manager: CRUD, preview with variable substitution
- AI Settings (P1): toggle on/off, model selection, backend URL
- Agent Profile: name, region
- Backend Config: API endpoint, auth token
- Permissions: quick links for Accessibility and Overlay
- Debug: service logs, test node parsing

## 6. Non-Functional Requirements

- Template injection latency: < 100ms
- AI reply generation: < 5s end-to-end
- Battery: event-driven only, no polling, < 50MB RAM
- Offline: templates fully offline; AI requires network
- Security: API tokens in EncryptedSharedPreferences, ZERO chat persistence to disk
- Compatibility: WhatsApp v2.24.x+ and WhatsApp Business

## 7. Success Metrics

- Agent response time: 50% reduction target
- Template usage rate: 70%+ of replies via templates or AI
- Message consistency: measured by ops sampling
- Agent satisfaction: qualitative feedback after 2-week pilot

## 8. Risks & Mitigations

| Risk | Mitigation |
|---|---|
| WhatsApp update breaks parsing | Multi-strategy parser + remote config for resource IDs |
| WhatsApp TOS concern | Never auto-sends — agent must tap Send; no automation of send button |
| Battery drain | Event-driven only; pause when WA not foreground |
| AI hallucination | Agent MUST review before sending; "Review before sending" disclaimer |
| Data leak | Zero disk persistence; HTTPS only; memory-only customer context |

## 9. Out of Scope

- Auto-sending messages (agent must always tap Send)
- WhatsApp Web / Desktop support
- Image / voice / video message handling
- iOS version
- Translation features
- WhatsApp group chat support
- Multi-device template sync (future)

## 10. Timeline

| Phase | Duration | Deliverables |
|---|---|---|
| P0 | 2 weeks | AccessibilityService, Overlay, Templates, Settings |
| P1 | 2 weeks | AI Engine, Backend Integration, Customer Context |
| Polish | 1 week | Bug fixes, WhatsApp version testing, pilot rollout |
