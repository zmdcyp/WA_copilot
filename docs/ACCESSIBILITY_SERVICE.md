# AccessibilityService Implementation Guide

## 1. Service Configuration

### AndroidManifest.xml

```xml
<service
    android:name=".accessibility.WhatsAppAccessibilityService"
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

### res/xml/accessibility_service_config.xml

```xml
<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowContentChanged|typeWindowStateChanged|typeViewTextChanged|typeNotificationStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagDefault|flagIncludeNotImportantViews|flagReportViewIds|flagRetrieveInteractiveWindows"
    android:canRetrieveWindowContent="true"
    android:notificationTimeout="300"
    android:packageNames="com.whatsapp,com.whatsapp.w4b"
    android:settingsActivity="com.zanda.copilot.template.ui.TemplateManagerActivity"
    android:description="@string/accessibility_service_description" />
```

Key flags:
- `flagIncludeNotImportantViews`: get ALL nodes including message containers
- `flagReportViewIds`: include `viewIdResourceName` — critical for Layer 1 parsing
- `flagRetrieveInteractiveWindows`: access windows beyond the top one
- `notificationTimeout="300"`: 300ms system-level debounce

## 2. WhatsApp Node Tree — Known Resource IDs

These IDs are from WhatsApp v2.24.x–v2.25.x. Store in remote config for hot-update.

```
CHAT SCREEN:
├── com.whatsapp:id/conversation_contact_name   → TextView (contact name)
├── com.whatsapp:id/conversation_contact_status  → TextView (online/typing)
├── com.whatsapp:id/list                        → ListView (older versions)
├── com.whatsapp:id/message_list                → RecyclerView (newer versions)
│   ├── [message row] → ViewGroup
│   │   ├── com.whatsapp:id/message_text        → TextView (body)
│   │   ├── com.whatsapp:id/caption             → TextView (media caption)
│   │   ├── com.whatsapp:id/date                → TextView (timestamp)
│   │   └── com.whatsapp:id/message_status      → ImageView (✓✓, outgoing only)
│   └── ...
├── com.whatsapp:id/entry                       → EditText (input field)
├── com.whatsapp:id/send                        → ImageButton (send)
├── com.whatsapp:id/voice_note_btn              → ImageButton (mic)
└── com.whatsapp:id/emoji_picker_btn            → ImageButton (emoji)

CONTACT LIST:
├── com.whatsapp:id/contact_list                         → RecyclerView
├── com.whatsapp:id/conversations_row_contact_name       → TextView
└── com.whatsapp:id/conversations_row_date               → TextView
```

## 3. Incoming vs Outgoing Detection

Three methods in priority order:

**Method 1 — Status indicator** (most reliable):
- `com.whatsapp:id/message_status` only exists on outgoing messages
- If present → outgoing; if absent → incoming

**Method 2 — Content description**:
- Outgoing: `"You: message text"`
- Incoming: `"Contact Name: message text"`

**Method 3 — Bounds heuristic** (fallback):
- `node.getBoundsInScreen(rect)`
- Outgoing: `rect.left > screenWidth * 0.3`
- Incoming: `rect.left < screenWidth * 0.3`

## 4. Core Code Patterns

### Event Debouncing

```kotlin
class WhatsAppAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var pendingRunnable: Runnable? = null
    private val DEBOUNCE_MS = 300L

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!isWhatsAppEvent(event)) return
        pendingRunnable?.let { handler.removeCallbacks(it) }
        pendingRunnable = Runnable { processEvent(event.eventType) }
        handler.postDelayed(pendingRunnable!!, DEBOUNCE_MS)
    }

    private fun isWhatsAppEvent(event: AccessibilityEvent): Boolean {
        return event.packageName?.toString() in setOf("com.whatsapp", "com.whatsapp.w4b")
    }

    private fun processEvent(eventType: Int) {
        val root = rootInActiveWindow ?: return
        val screenType = ScreenDetector.detect(root)
        when (screenType) {
            ScreenType.CHAT -> {
                val chat = MessageExtractor.extract(root, resources.displayMetrics.widthPixels)
                chat?.let { CopilotState.onChatDetected(it) }
            }
            else -> CopilotState.onChatLeft()
        }
    }
}
```

### Safe Node Traversal

```kotlin
object NodeParser {
    fun findNodeById(root: AccessibilityNodeInfo?, resourceId: String): AccessibilityNodeInfo? {
        root ?: return null
        return root.findAccessibilityNodeInfosByViewId(resourceId)?.firstOrNull()
    }

    fun findNodeByClass(root: AccessibilityNodeInfo?, className: String, maxDepth: Int = 10): AccessibilityNodeInfo? {
        root ?: return null
        if (root.className?.toString() == className) return root
        if (maxDepth <= 0) return null
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            val found = findNodeByClass(child, className, maxDepth - 1)
            if (found != null) return found
        }
        return null
    }
}
```

### Screen Type Detection

```kotlin
object ScreenDetector {
    fun detect(root: AccessibilityNodeInfo?): ScreenType {
        root ?: return ScreenType.OTHER
        val hasInput = NodeParser.findNodeById(root, "com.whatsapp:id/entry") != null
        val hasMessageList = NodeParser.findNodeById(root, "com.whatsapp:id/message_list") != null
            || NodeParser.findNodeById(root, "com.whatsapp:id/list") != null
        if (hasInput && hasMessageList) return ScreenType.CHAT
        val hasContactList = NodeParser.findNodeById(root, "com.whatsapp:id/contact_list") != null
        if (hasContactList) return ScreenType.CONTACT_LIST
        return ScreenType.OTHER
    }
}
```

### Message Extraction

```kotlin
object MessageExtractor {
    fun extract(root: AccessibilityNodeInfo, screenWidth: Int): ExtractedChat? {
        val contactName = NodeParser.findNodeById(root, "com.whatsapp:id/conversation_contact_name")
            ?.text?.toString() ?: return null
        val messageListNode = NodeParser.findNodeById(root, "com.whatsapp:id/message_list")
            ?: NodeParser.findNodeById(root, "com.whatsapp:id/list") ?: return null

        val messages = mutableListOf<ChatMessage>()
        for (i in 0 until messageListNode.childCount) {
            val row = messageListNode.getChild(i) ?: continue
            extractMessage(row, screenWidth)?.let { messages.add(it) }
        }
        val inputNode = NodeParser.findNodeById(root, "com.whatsapp:id/entry")
        return ExtractedChat(contactName, messages.takeLast(10), inputNode, ScreenType.CHAT)
    }

    private fun extractMessage(row: AccessibilityNodeInfo, screenWidth: Int): ChatMessage? {
        val textNode = NodeParser.findNodeById(row, "com.whatsapp:id/message_text")
            ?: NodeParser.findNodeById(row, "com.whatsapp:id/caption")
        val text = textNode?.text?.toString() ?: return null
        val hasStatus = NodeParser.findNodeById(row, "com.whatsapp:id/message_status") != null
        val desc = row.contentDescription?.toString() ?: ""
        val isOutgoing = hasStatus || desc.startsWith("You:")
            || run {
                val rect = android.graphics.Rect()
                row.getBoundsInScreen(rect)
                rect.left > screenWidth * 0.3
            }
        val timestamp = NodeParser.findNodeById(row, "com.whatsapp:id/date")?.text?.toString()
        return ChatMessage(text, isOutgoing, timestamp, null)
    }
}
```

### Input Injection

```kotlin
object InputInjector {
    fun inject(inputNode: AccessibilityNodeInfo?, text: String): Boolean {
        inputNode ?: return false
        // Method 1: ACTION_SET_TEXT (preferred)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val success = inputNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (success) return true
        // Method 2: clipboard paste (fallback)
        return try {
            inputNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            inputNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            true
        } catch (e: Exception) { false }
    }
}
```

## 5. Remote Config for WhatsApp IDs

```kotlin
data class WhatsAppNodeConfig(
    val messageListIds: List<String> = listOf(
        "com.whatsapp:id/message_list", "com.whatsapp:id/list", "com.whatsapp:id/ptt_list"
    ),
    val inputFieldIds: List<String> = listOf("com.whatsapp:id/entry"),
    val contactNameIds: List<String> = listOf(
        "com.whatsapp:id/conversation_contact_name", "com.whatsapp:id/conversation_contact"
    ),
    val messageTextIds: List<String> = listOf(
        "com.whatsapp:id/message_text", "com.whatsapp:id/caption", "com.whatsapp:id/chat_message_text"
    ),
    val messageStatusIds: List<String> = listOf(
        "com.whatsapp:id/message_status", "com.whatsapp:id/status"
    )
)
```

When parsing, iterate through the list and use the first match. When WhatsApp updates break parsing, push new config JSON without app update.

## 6. Testing

Dump WhatsApp node tree for analysis:
```bash
adb shell uiautomator dump /sdcard/wa_tree.xml
adb pull /sdcard/wa_tree.xml
```

Check service status:
```bash
adb shell dumpsys accessibility | grep zanda
```

Debug log the node tree on parse failure:
```kotlin
fun dumpTree(node: AccessibilityNodeInfo?, depth: Int = 0): String {
    node ?: return ""
    val indent = "  ".repeat(depth)
    val sb = StringBuilder()
    sb.appendLine("$indent${node.className} [${node.viewIdResourceName}] text=${node.text}")
    for (i in 0 until node.childCount) dumpTree(node.getChild(i), depth + 1)
    return sb.toString()
}
```

## 7. Performance

- Only process WhatsApp package events (configured in XML)
- 300ms debounce
- Event-driven only, no polling
- Recycle AccessibilityNodeInfo objects
- Parse on Dispatchers.Default, overlay updates on Dispatchers.Main
