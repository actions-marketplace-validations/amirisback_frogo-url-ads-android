package com.frogobox.urlads.internal.ui

import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient

/** Client for a WebView that is being destroyed, so a renderer crash at that moment cannot crash the host app. */
internal object RetiredWebViewClient : WebViewClient() {
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = true
}
