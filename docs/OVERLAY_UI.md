# Overlay UI Design Specification

## 1. Permissions

```xml
<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
```

Runtime check:
```kotlin
if (!Settings.canDrawOverlays(context)) {
    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")))
}
```

## 2. States & Transitions

```
                    WhatsApp chat detected
        HIDDEN ────────────────────────────→ COLLAPSED (FAB)
          ↑                                     │ ↑
          │ WA leaves foreground                 │ │ collapse / injection done
          │                            user tap │ │
          │                                     ▼ │
          │                                 EXPANDED (panel)
          │                                     │
          │                            tap item │
          │                                     ▼
          └──────────────────────────── INJECTING
                   auto-collapse 1s
```

## 3. Collapsed State — FAB

- 48dp circle, semi-transparent background, Zanda lightning icon
- Anchored to right edge, vertically draggable (snap to right only)
- Tap → expand panel
- Long press → open Co-pilot settings app
- Double tap → hide for current chat session (reappears on next chat)
- Red dot badge when AI suggestions ready (P1)

## 4. Expanded State — Panel

280dp wide × up to 420dp tall, anchored at FAB's Y position on right edge.

**Layout (top to bottom)**:

1. **Header**: contact name + context line (e.g. "₨45,000 · 12 days overdue") + collapse ✕ button
2. **Tab bar**: `Templates` | `AI` (P1, shows dot badge when ready)
3. **Language toggle**: `[EN]` `[UR]` pills — filters all cards to selected language. Persisted in SharedPreferences.
4. **Suggestion cards**: scrollable RecyclerView
5. **Loading spinner**: shown while AI generates (P1)

## 5. Suggestion Card Layout

Each card contains:
- **Badges row**: category badge ("Follow-up") + language badge ("EN" / "UR") + tone badge for AI ("Polite" / "Firm")
- **Preview text**: max 3 lines, 13sp, ellipsized

Interactions:
- **Tap**: resolve variables → inject into WhatsApp input → toast "Injected — review and send" → auto-collapse 1s
- **Long press**: full text preview dialog before injection

## 6. OverlayService Implementation

```kotlin
class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var fabView: View? = null
    private var panelView: View? = null
    private var state = OverlayState.HIDDEN

    enum class OverlayState { HIDDEN, COLLAPSED, EXPANDED, INJECTING }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        inflateFab()
        inflatePanel()
    }

    fun onChatDetected(chat: ExtractedChat) {
        updateHeader(chat.contactName)
        loadTemplates()
        if (state == OverlayState.HIDDEN) { showFab(); state = OverlayState.COLLAPSED }
    }

    fun onChatLeft() {
        hideFab(); hidePanel(); state = OverlayState.HIDDEN
    }

    private fun expand() {
        hideFab()
        windowManager.addView(panelView, panelParams)
        state = OverlayState.EXPANDED
    }

    private fun collapse() {
        hidePanel(); showFab(); state = OverlayState.COLLAPSED
    }

    fun injectAndCollapse(text: String, inputNode: AccessibilityNodeInfo?) {
        state = OverlayState.INJECTING
        val ok = InputInjector.inject(inputNode, text)
        showToast(if (ok) "Injected — review and send" else "Failed — copy manually")
        handler.postDelayed({ collapse() }, 1000)
    }

    override fun onDestroy() {
        fabView?.let { if (it.parent != null) windowManager.removeView(it) }
        panelView?.let { if (it.parent != null) windowManager.removeView(it) }
        super.onDestroy()
    }
}
```

## 7. WindowManager Params

```kotlin
// FAB
val fabParams = WindowManager.LayoutParams(
    WRAP_CONTENT, WRAP_CONTENT,
    TYPE_APPLICATION_OVERLAY,
    FLAG_NOT_FOCUSABLE or FLAG_LAYOUT_IN_SCREEN,
    PixelFormat.TRANSLUCENT
).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }

// Panel
val panelParams = WindowManager.LayoutParams(
    dp(280), WRAP_CONTENT,
    TYPE_APPLICATION_OVERLAY,
    FLAG_NOT_FOCUSABLE or FLAG_LAYOUT_IN_SCREEN,
    PixelFormat.TRANSLUCENT
).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
```

## 8. Communication with AccessibilityService

Shared Hilt singleton with StateFlow:

```kotlin
@Singleton
class CopilotState @Inject constructor() {
    private val _chatState = MutableStateFlow<ExtractedChat?>(null)
    val chatState: StateFlow<ExtractedChat?> = _chatState

    private val _inputNode = MutableStateFlow<AccessibilityNodeInfo?>(null)
    val inputNode: StateFlow<AccessibilityNodeInfo?> = _inputNode

    fun onChatDetected(chat: ExtractedChat) {
        _chatState.value = chat
        _inputNode.value = chat.inputFieldNode
    }
    fun onChatLeft() {
        _chatState.value = null
        _inputNode.value = null
    }
}
```

OverlayService collects `chatState` in `onCreate`:
```kotlin
lifecycleScope.launch {
    copilotState.chatState.collect { chat ->
        if (chat != null) onChatDetected(chat) else onChatLeft()
    }
}
```

## 9. FAB Drag Handling

```kotlin
private var initialY = 0
private var initialTouchY = 0f

fab.setOnTouchListener { _, event ->
    when (event.action) {
        MotionEvent.ACTION_DOWN -> {
            initialY = fabParams.y
            initialTouchY = event.rawY
            false // allow click
        }
        MotionEvent.ACTION_MOVE -> {
            fabParams.y = initialY + (event.rawY - initialTouchY).toInt()
            windowManager.updateViewLayout(fabView, fabParams)
            true
        }
        else -> false
    }
}
```

## 10. Panel Animation

Expand/collapse: `ValueAnimator` on width (0→280dp) and alpha (0→1), 200ms, `AccelerateDecelerateInterpolator`.

FAB pulse when AI suggestions arrive: scale 1.0→1.15→1.0, 400ms, once.
