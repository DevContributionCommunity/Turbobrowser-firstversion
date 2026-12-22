package com.turbobrowser.app

import android.content.Context
import android.view.View
import android.webkit.WebView

/**
 * Custom WebView that keeps media playback alive when the screen turns off
 * or the app moves to the background (when background playback is enabled).
 */
class BackgroundWebView(
    context: Context,
    private val keepAliveProvider: () -> Boolean
) : WebView(context) {

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepAliveProvider() && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }
}
