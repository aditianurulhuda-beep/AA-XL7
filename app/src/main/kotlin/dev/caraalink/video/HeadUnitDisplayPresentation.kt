package dev.caraalink.video

import android.app.Presentation
import android.content.Context
import android.media.AudioManager
import dev.caraalink.aa.label
import dev.caraalink.diagnostics.DiagnosticLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
 * Presentation for the "head unit display" mode: renders a web page
 * (default YouTube) on the car's virtual display instead of an Android Auto
 * session. The phone screen can be off while this runs, because the content
 * lives on the virtual display, not on the phone's physical screen.
 */
class HeadUnitDisplayPresentation(
    context: Context,
    display: Display,
    private val url: String,
) : Presentation(context, display) {

    private var webView: WebView? = null
    private val audioLogger = DiagnosticLogger(context, "head-unit-display")

    /** Global hook so the phone UI can push text into the car WebView. */
    companion object {
        private val _current = MutableStateFlow<HeadUnitDisplayPresentation?>(null)
        val currentFlow: StateFlow<HeadUnitDisplayPresentation?> = _current

        var current: HeadUnitDisplayPresentation?
            get() = _current.value
            set(value) { _current.value = value }

        /** Hosts allowed to request audio capture. */
        val ALLOWED_CAPTURE_HOSTS = setOf(
            "m.youtube.com",
            "www.youtube.com",
            "youtube.com",
        )

        /** Debug-only mock instance, if any. */
        @Volatile
        var mockInstance: HeadUnitDisplayPresentation? = null

        /**
         * Debug-only mock: builds a presentation-like object with a hidden
         * WebView so the head unit display keyboard can be exercised without a
         * car. The WebView is not attached to a window, so typing changes the
         * hidden document only and is not visible on screen. Never shown on a
         * display. The url is unused in mock mode; a placeholder document is
         * loaded instead.
         */
        @androidx.annotation.VisibleForTesting
        fun mock(context: Context): HeadUnitDisplayPresentation {
            val display = context.getSystemService(android.hardware.display.DisplayManager::class.java)
                .getDisplay(android.view.Display.DEFAULT_DISPLAY)
            val instance = HeadUnitDisplayPresentation(context, display, "")
            instance.webView = WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                loadData(
                    "<html><body><input id=\"i\" autofocus></body></html>",
                    "text/html",
                    "utf-8",
                )
                requestFocus()
            }
            mockInstance = instance
            current = instance
            return instance
        }
    }

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val am = getContext().getSystemService(AudioManager::class.java)
        val outputs = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        audioLogger.log(
            "audio output devices at create: " +
                "${outputs?.joinToString { it.label() } ?: "none"}",
        )
        val root = FrameLayout(getContext()).apply {
            setBackgroundColor(Color.BLACK)
        }
        // Presentation.getContext() is the display-themed context.
        val webView = WebView(getContext()).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            // Tablet/desktop layout: the car display is wide (1024x592), so use
            // the wide viewport and let sites serve their tablet version.
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            isFocusable = true
            isFocusableInTouchMode = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: android.webkit.WebResourceRequest?,
                ): Boolean {
                    val scheme = request?.url?.scheme?.lowercase()
                    return scheme != "https" && scheme != "http"
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    // Gate microphone access on an allow-listed origin (host equality).
                    val host = request.origin?.host?.lowercase().orEmpty()
                    val allowed = host in ALLOWED_CAPTURE_HOSTS
                    if (!allowed) {
                        request.deny()
                        return
                    }
                    // Only audio capture is needed (voice search); never grant
                    // camera capture, which could record the cabin.
                    val resources = request.resources.filter { res ->
                        res == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                    }.toTypedArray()
                    if (resources.isNotEmpty()) request.grant(resources) else request.deny()
                }

                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    customView = view
                    customViewCallback = callback
                    this@HeadUnitDisplayPresentation.webView?.visibility = View.GONE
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
                    this@HeadUnitDisplayPresentation.webView?.visibility = View.VISIBLE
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
        (customView?.parent as? ViewGroup)?.removeView(customView)
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        HeadUnitDisplayPresentation.current = null
        webView?.destroy()
        webView = null
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        HeadUnitDisplayPresentation.current = this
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
        if (wv.canGoBack()) wv.goBack() else wv.evaluateJavascript("history.back();", null)
    }

    /** Go forward in the WebView history. */
    fun goForward() {
        val wv = webView ?: return
        wv.requestFocus()
        if (wv.canGoForward()) {
            wv.goForward()
        } else {
            wv.evaluateJavascript("if (window.history && window.history.length > 1) history.forward();", null)
        }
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

    /** Move focus to the next focusable element on the car page. */
    fun tab() {
        val wv = webView ?: return
        wv.requestFocus()
        val js = "(function(){" +
            "var focusable='a[href],button,input,textarea,select,[tabindex],[contenteditable]';" +
            "var els=Array.from(document.querySelectorAll(focusable)).filter(function(e){" +
            "if(e.getAttribute('tabindex')==='-1') return false;" +
            "var rects=e.getClientRects();" +
            "return (rects && rects.length>0) || e.offsetParent!==null || " +
            "e===document.body || e===document.documentElement;" +
            "});" +
            "if(!els.length) return;" +
            "var idx=els.indexOf(document.activeElement);" +
            "var next=els[(idx+1+els.length)%els.length];" +
            "if(next){next.focus(); try{next.scrollIntoView({block:'nearest',inline:'nearest'});}catch(err){}}" +
            "})();"
        wv.evaluateJavascript(js, null)
    }

    /** Scroll the car page up. */
    fun arrowUp() {
        val wv = webView ?: return
        val js = "(function(){" +
            "var init={key:'ArrowUp',code:'ArrowUp',keyCode:38,which:38,bubbles:true,cancelable:true};" +
            "var active=document.activeElement;" +
            "if(active) active.dispatchEvent(new KeyboardEvent('keydown',init));" +
            "window.dispatchEvent(new KeyboardEvent('keydown',init));" +
            "window.scrollBy(0,-240);" +
            "if(active) active.dispatchEvent(new KeyboardEvent('keyup',init));" +
            "})();"
        wv.evaluateJavascript(js, null)
    }

    /** Scroll the car page down. */
    fun arrowDown() {
        val wv = webView ?: return
        val js = "(function(){" +
            "var init={key:'ArrowDown',code:'ArrowDown',keyCode:40,which:40,bubbles:true,cancelable:true};" +
            "var active=document.activeElement;" +
            "if(active) active.dispatchEvent(new KeyboardEvent('keydown',init));" +
            "window.dispatchEvent(new KeyboardEvent('keydown',init));" +
            "window.scrollBy(0,240);" +
            "if(active) active.dispatchEvent(new KeyboardEvent('keyup',init));" +
            "})();"
        wv.evaluateJavascript(js, null)
    }

    /** Scroll the car page left. */
    fun arrowLeft() {
        val wv = webView ?: return
        val js = "(function(){" +
            "var active=document.activeElement;" +
            "if(active&&(active.tagName==='INPUT'||active.tagName==='TEXTAREA')&&active.selectionStart!==undefined){" +
            "var p=Math.max(0,active.selectionStart-1);active.selectionStart=active.selectionEnd=p;return;}" +
            "var init={key:'ArrowLeft',code:'ArrowLeft',keyCode:37,which:37,bubbles:true,cancelable:true};" +
            "if(active) active.dispatchEvent(new KeyboardEvent('keydown',init));" +
            "window.dispatchEvent(new KeyboardEvent('keydown',init));" +
            "window.scrollBy(-240,0);" +
            "if(active) active.dispatchEvent(new KeyboardEvent('keyup',init));" +
            "})();"
        wv.evaluateJavascript(js, null)
    }

    /** Scroll the car page right. */
    fun arrowRight() {
        val wv = webView ?: return
        val js = "(function(){" +
            "var active=document.activeElement;" +
            "if(active&&(active.tagName==='INPUT'||active.tagName==='TEXTAREA')&&active.selectionStart!==undefined){" +
            "var p=Math.min(active.value.length,active.selectionStart+1);" +
            "active.selectionStart=active.selectionEnd=p;return;}" +
            "var init={key:'ArrowRight',code:'ArrowRight',keyCode:39,which:39,bubbles:true,cancelable:true};" +
            "if(active) active.dispatchEvent(new KeyboardEvent('keydown',init));" +
            "window.dispatchEvent(new KeyboardEvent('keydown',init));" +
            "window.scrollBy(240,0);" +
            "if(active) active.dispatchEvent(new KeyboardEvent('keyup',init));" +
            "})();"
        wv.evaluateJavascript(js, null)
    }

    /** Delete the last character (or selection) in the focused field. */
    fun backspace() {
        val wv = webView ?: return
        val js = "(function(){var el=document.activeElement; if(!el||el.value===undefined) return; " +
            "var s=el.selectionStart, e=el.selectionEnd, v=el.value, changed=false; " +
            "if(typeof s!=='number'){if(v.length>0){el.value=v.slice(0,-1); changed=true;}} " +
            "else if(s!==e){el.value=v.slice(0,s)+v.slice(e); el.selectionStart=el.selectionEnd=s; changed=true;} " +
            "else if(s>0){el.value=v.slice(0,s-1)+v.slice(s); el.selectionStart=el.selectionEnd=s-1; changed=true;} " +
            "if(changed){el.dispatchEvent(new Event('input',{bubbles:true}));}})();"
        wv.evaluateJavascript(js, null)
    }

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
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")
}
