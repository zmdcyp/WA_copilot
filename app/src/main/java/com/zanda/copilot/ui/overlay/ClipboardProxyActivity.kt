package com.zanda.copilot.ui.overlay

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import timber.log.Timber

/**
 * Invisible activity whose sole purpose is to gain foreground status for long enough
 * to read the clipboard, then forward the text to OverlayService and finish.
 *
 * Needed because Android 10+ only lets foreground apps read the clipboard — a
 * background foreground-service does NOT qualify. Starting this activity from the
 * overlay tap briefly makes us a "foreground app" per Android's policy, so
 * ClipboardManager.primaryClip works.
 *
 * Important: clipboard access only works once the window gains focus, so we read
 * in onWindowFocusChanged, NOT in onCreate.
 */
class ClipboardProxyActivity : Activity() {

    private var handled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Timber.i("ClipboardProxyActivity onCreate")
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        Timber.i("ClipboardProxyActivity onWindowFocusChanged hasFocus=$hasFocus handled=$handled")
        if (!hasFocus || handled) return
        handled = true

        val text = readClipboardSafely()
        Timber.i("Clipboard read: ${text?.take(40)?.let { "'$it' (len=${text.length})" } ?: "null"}")

        if (text.isNullOrBlank()) {
            Toast.makeText(this, "Clipboard is empty — copy a message first", Toast.LENGTH_SHORT).show()
        } else {
            val intent = Intent(this, OverlayService::class.java).apply {
                action = OverlayService.ACTION_SHOW_PANEL
                putExtra(OverlayService.EXTRA_CLIPBOARD_TEXT, text)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
                Timber.i("Forwarded clipboard to OverlayService")
            } catch (e: Exception) {
                Timber.e(e, "Failed to forward clipboard to OverlayService")
            }
        }

        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun readClipboardSafely(): String? {
        return try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            if (!clipboard.hasPrimaryClip()) {
                Timber.w("ClipboardManager.hasPrimaryClip() == false")
                return null
            }
            val clip = clipboard.primaryClip ?: return null
            if (clip.itemCount == 0) return null
            clip.getItemAt(0).coerceToText(this).toString()
        } catch (e: Exception) {
            Timber.e(e, "Clipboard read failed")
            null
        }
    }
}
