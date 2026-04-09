package com.zanda.copilot.ui.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.zanda.copilot.R
import com.zanda.copilot.ai.AiReplyEngine
import com.zanda.copilot.ai.AiResult
import com.zanda.copilot.domain.model.AiSuggestion
import com.zanda.copilot.ui.main.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class OverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    @Inject lateinit var aiReplyEngine: AiReplyEngine

    private lateinit var windowManager: WindowManager
    private var fabView: ComposeView? = null
    private var panelView: ComposeView? = null
    private var overlayState = OverlayState.HIDDEN
    private var savedFabX: Int? = null
    private var savedFabY: Int? = null
    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val store = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = store

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    enum class OverlayState { HIDDEN, COLLAPSED, EXPANDED }

    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "copilot_overlay"
        const val ACTION_SHOW_PANEL = "com.zanda.copilot.action.SHOW_PANEL"
        const val EXTRA_CLIPBOARD_TEXT = "clipboard_text"
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        startAsForeground()
        showFab()
        overlayState = OverlayState.COLLAPSED

        Timber.i("OverlayService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SHOW_PANEL) {
            val text = intent.getStringExtra(EXTRA_CLIPBOARD_TEXT).orEmpty()
            if (text.isBlank()) {
                Toast.makeText(this, "Clipboard is empty — copy a message first", Toast.LENGTH_SHORT).show()
            } else {
                expand(clipboardText = text)
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        removeFab()
        removePanel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    // --- Foreground notification ---

    private fun startAsForeground() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Copilot Overlay",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the floating Copilot ball active"
            setShowBadge(false)
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_copilot_fab)
            .setContentTitle("WA Copilot running")
            .setContentText("Tap the floating ball to analyze clipboard")
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    // --- FAB ---

    private fun showFab() {
        if (fabView != null) return

        val fabSizePx = dpToPx(48)
        val metrics = resources.displayMetrics
        // Remember previous position across hide/show cycles so the ball stays where the user put it.
        val initialX = savedFabX ?: (metrics.widthPixels - fabSizePx - dpToPx(8))
        val initialY = savedFabY ?: ((metrics.heightPixels - fabSizePx) / 2)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        val view = createComposeView {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    // ~55% opacity green so background content shows through
                    .background(Color(0x8C1B5E20)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_copilot_fab),
                    contentDescription = "Copilot",
                    tint = Color(0xCCFFFFFF),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Raw touch listener — distinguishes tap vs drag, and moves the window on drag.
        var touchStartRawX = 0f
        var touchStartRawY = 0f
        var paramStartX = 0
        var paramStartY = 0
        var downTime = 0L
        var didDrag = false
        val touchSlop = dpToPx(6)

        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    touchStartRawX = event.rawX
                    touchStartRawY = event.rawY
                    paramStartX = params.x
                    paramStartY = params.y
                    downTime = System.currentTimeMillis()
                    didDrag = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchStartRawX
                    val dy = event.rawY - touchStartRawY
                    if (!didDrag && (kotlin.math.abs(dx) > touchSlop || kotlin.math.abs(dy) > touchSlop)) {
                        didDrag = true
                    }
                    if (didDrag) {
                        val newX = (paramStartX + dx).toInt()
                        val newY = (paramStartY + dy).toInt()
                        // Clamp so at least half the ball stays on screen.
                        val halfSize = fabSizePx / 2
                        params.x = newX.coerceIn(-halfSize, metrics.widthPixels - halfSize)
                        params.y = newY.coerceIn(-halfSize, metrics.heightPixels - halfSize)
                        if (v.isAttachedToWindow) {
                            windowManager.updateViewLayout(v, params)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dt = System.currentTimeMillis() - downTime
                    if (!didDrag && dt < 500) {
                        Timber.i("FAB tapped")
                        onFabClicked()
                    } else if (didDrag) {
                        // Persist position for next show.
                        savedFabX = params.x
                        savedFabY = params.y
                    }
                    v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (didDrag) {
                        savedFabX = params.x
                        savedFabY = params.y
                    }
                    true
                }
                else -> false
            }
        }

        fabView = view
        windowManager.addView(view, params)
    }

    private fun removeFab() {
        fabView?.let { if (it.isAttachedToWindow) windowManager.removeView(it) }
        fabView = null
    }

    // --- Clipboard flow ---

    private fun onFabClicked() {
        Timber.i("onFabClicked: launching ClipboardProxyActivity")
        // Android 10+ restricts clipboard access to focused apps. Launch a transparent
        // proxy activity that briefly gains foreground, reads the clipboard, and then
        // forwards the text back to this service via ACTION_SHOW_PANEL.
        val intent = Intent(this, ClipboardProxyActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }
        try {
            startActivity(intent)
            Timber.i("startActivity(ClipboardProxyActivity) returned")
        } catch (e: Exception) {
            Timber.e(e, "Failed to launch ClipboardProxyActivity")
            Toast.makeText(this, "Unable to read clipboard: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun expand(clipboardText: String) {
        removeFab()
        // If a panel is already visible (e.g. user reopened), replace it.
        removePanel()

        val params = WindowManager.LayoutParams(
            dpToPx(300),
            dpToPx(460),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }

        val view = createComposeView {
            ClipboardPanel(clipboardText = clipboardText)
        }

        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                collapse()
                true
            } else {
                false
            }
        }

        panelView = view
        windowManager.addView(view, params)
        overlayState = OverlayState.EXPANDED
    }

    private fun collapse() {
        removePanel()
        showFab()
        overlayState = OverlayState.COLLAPSED
    }

    private fun removePanel() {
        panelView?.let { if (it.isAttachedToWindow) windowManager.removeView(it) }
        panelView = null
    }

    private fun onSuggestionSelected(suggestion: AiSuggestion) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("copilot_reply", suggestion.text))
        Toast.makeText(this, "Copied — paste in your chat app", Toast.LENGTH_SHORT).show()
        handler.postDelayed({ collapse() }, 400)
    }

    // --- Compose UI ---

    @Composable
    private fun ClipboardPanel(clipboardText: String) {
        var aiResult by remember { mutableStateOf<AiResult>(AiResult.Loading) }

        LaunchedEffect(clipboardText) {
            aiResult = AiResult.Loading
            serviceScope.launch {
                aiResult = aiReplyEngine.analyzeClipboard(clipboardText)
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            shadowElevation = 8.dp,
            color = Color(0xFFF5F5F5),
            modifier = Modifier.fillMaxSize()
        ) {
            Column {
                // Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1B5E20))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "AI Suggestions",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                // Clipboard preview
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFE8F5E9))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Clipboard:",
                        fontSize = 10.sp,
                        color = Color(0xFF1B5E20),
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = clipboardText.take(120) + if (clipboardText.length > 120) "..." else "",
                        fontSize = 11.sp,
                        color = Color(0xFF333333),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Content area
                AiContent(aiResult) { suggestion ->
                    onSuggestionSelected(suggestion)
                }
            }
        }
    }

    @Composable
    private fun AiContent(
        aiResult: AiResult,
        onSuggestionSelected: (AiSuggestion) -> Unit
    ) {
        when (aiResult) {
            is AiResult.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = Color(0xFF1B5E20),
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Generating suggestions...",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                }
            }
            is AiResult.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "AI unavailable",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFFF9800)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = aiResult.message,
                            fontSize = 11.sp,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            is AiResult.Success -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(aiResult.suggestions) { suggestion ->
                        AiSuggestionCard(
                            suggestion = suggestion,
                            onClick = { onSuggestionSelected(suggestion) }
                        )
                    }
                    if (aiResult.latencyMs > 0) {
                        item {
                            Text(
                                text = "Generated in ${aiResult.latencyMs}ms",
                                fontSize = 10.sp,
                                color = Color.LightGray,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun AiSuggestionCard(
        suggestion: AiSuggestion,
        onClick: () -> Unit
    ) {
        val toneColor = when (suggestion.tone) {
            "polite" -> Color(0xFF4CAF50)
            "firm" -> Color(0xFFFF9800)
            "escalation" -> Color(0xFFF44336)
            else -> Color.Gray
        }
        val toneLabel = when (suggestion.tone) {
            "polite" -> "Polite"
            "firm" -> "Firm"
            "escalation" -> "Escalation"
            else -> suggestion.tone
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.White,
            shadowElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Text(
                        text = toneLabel,
                        fontSize = 10.sp,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(toneColor)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Text(
                        text = suggestion.language.uppercase(),
                        fontSize = 10.sp,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF757575))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = suggestion.text,
                    fontSize = 12.sp,
                    color = Color(0xFF333333),
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
            }
        }
    }

    private fun createComposeView(content: @Composable () -> Unit): ComposeView {
        return ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@OverlayService)
            setViewTreeViewModelStoreOwner(this@OverlayService)
            setViewTreeSavedStateRegistryOwner(this@OverlayService)
            setContent(content)
        }
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}
