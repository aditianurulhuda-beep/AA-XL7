package dev.caraalink.video

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Display
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.os.SystemClock
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/**
 * Experimental presentation for the "mirror" mode: renders a web page
 * (default YouTube) on the car's virtual display instead of an Android Auto
 * session. The phone screen can be off while this runs, because the content
 * lives on the virtual display, not on the phone's physical screen.
 */
class MirrorPresentation(
    context: Context,
    display: Display,
    private val url: String,
) : Presentation(context, display) {

    private var webView: WebView? = null

    /** Global hook so the phone UI can push text into the car WebView. */
    companion object {
        @Volatile var current: MirrorPresentation? = null

        // A phone user agent so sites serve their mobile layout on the wide car display.
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 7) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0.0.0 Mobile Safari/537.36"
    }

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.BLACK)
        }
        val webView = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            // Tablet/desktop layout: the car display is wide (1024x592), so use
            // the wide viewport and let sites serve their tablet version.
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            isFocusable = true
            isFocusableInTouchMode = true
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    // Allow microphone (and camera) access for web features such as
                    // voice search. Only grant resources that are actually requested.
                    val resources = request.resources.filter { res ->
                        res == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                            res == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                    }.toTypedArray()
                    if (resources.isNotEmpty()) request.grant(resources) else request.deny()
                }

                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    customView = view
                    customViewCallback = callback
                    this@MirrorPresentation.webView?.visibility = View.GONE
                    root.addView(
                        view,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }

                override fun onHideCustomView() {
                    customView?.let { root.removeView(it) }
                    customView = null
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                    this@MirrorPresentation.webView?.visibility = View.VISIBLE
                }
            }
        }
        this.webView = webView
        root.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        setContentView(root)
        webView.requestFocus()
        webView.loadUrl(url)
    }

    override fun onDetachedFromWindow() {
        customView?.let { (window?.decorView as? ViewGroup)?.removeView(it) }
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        MirrorPresentation.current = null
        webView?.destroy()
        webView = null
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        MirrorPresentation.current = this
    }

    /** Append [text] to the currently focused field in the car WebView. */
    fun typeText(text: String, append: Boolean = true) {
        val wv = webView ?: return
        if (text.isEmpty()) return
        val escaped = escapeJs(text)
        val valueExpr = if (append) "(el.value || '') + '$escaped'" else "'$escaped'"
        val js = "(function(){var el=document.activeElement; if(!el) return; " +
            "el.value=$valueExpr; " +
            "el.dispatchEvent(new Event('input',{bubbles:true})); " +
            "el.dispatchEvent(new Event('change',{bubbles:true}));})();"
        wv.evaluateJavascript(js, null)
    }

    /** Replace the focused field's value with empty. */
    fun clearFocused() {
        val wv = webView ?: return
        val js = "(function(){var el=document.activeElement; if(!el) return; " +
            "el.value=''; el.dispatchEvent(new Event('input',{bubbles:true}));})();"
        wv.evaluateJavascript(js, null)
    }

    /** Load [url] in the car WebView. */
    fun loadUrl(url: String) {
        webView?.loadUrl(url)
    }

    /** Go back in the WebView history. */
    fun goBack() {
        val wv = webView ?: return
        if (wv.canGoBack()) wv.goBack()
    }

    /** Go forward in the WebView history. */
    fun goForward() {
        val wv = webView ?: return
        if (wv.canGoForward()) wv.goForward()
    }

    /** Reload the current page. */
    fun reload() {
        webView?.reload()
    }

    /** Dispatch a key event to the car WebView (used for arrow/tab navigation). */
    fun sendKey(keyCode: Int) {
        val wv = webView ?: return
        val now = SystemClock.uptimeMillis()
        wv.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        wv.dispatchKeyEvent(KeyEvent(now, now + 1, KeyEvent.ACTION_UP, keyCode, 0))
    }

    fun arrowUp() = sendKey(KeyEvent.KEYCODE_DPAD_UP)
    fun arrowDown() = sendKey(KeyEvent.KEYCODE_DPAD_DOWN)
    fun arrowLeft() = sendKey(KeyEvent.KEYCODE_DPAD_LEFT)
    fun arrowRight() = sendKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    fun tab() = sendKey(KeyEvent.KEYCODE_TAB)

    /** Send an Enter key to the focused field. */
    fun sendEnter() {
        val wv = webView ?: return
        val js = "(function(){var el=document.activeElement; if(!el) return; " +
            "var e=new KeyboardEvent('keydown',{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}); " +
            "el.dispatchEvent(e); " +
            "var e2=new KeyboardEvent('keyup',{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}); " +
            "el.dispatchEvent(e2);})();"
        wv.evaluateJavascript(js, null)
    }

    private fun escapeJs(s: String): String =
        s.replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
}
