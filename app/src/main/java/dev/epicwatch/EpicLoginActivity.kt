package dev.epicwatch

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.net.Uri
import androidx.activity.ComponentActivity
import java.util.concurrent.Executors

/** Epic-hosted sign-in; only the one-time authorization response is read by EpicWatch. */
class EpicLoginActivity : ComponentActivity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var webView: WebView
    private var handlingCode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep sign-in edge-to-edge, but inset the content and WebView safely.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 0)
            setBackgroundColor(android.graphics.Color.rgb(13, 14, 20))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(16 + safe.left, 16 + safe.top, 16 + safe.right, safe.bottom)
            insets
        }
        val heading = TextView(this).apply {
            text = "Sign in to Epic"
            textSize = 22f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(4, 8, 4, 4)
        }
        status = TextView(this).apply {
            text = "Use Epic's official sign-in page. EpicWatch never sees your password."
            textSize = 13f
            setTextColor(android.graphics.Color.LTGRAY)
            setPadding(4, 4, 4, 12)
        }
        webView = WebView(this)
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        root.addView(heading)
        root.addView(status)
        root.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 4))
        root.addView(webView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        ViewCompat.requestApplyInsets(root)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.settings.javaScriptCanOpenWindowsAutomatically = false
        webView.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return request.url.scheme != "https" && request.url.scheme != "http"
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
                if (uri.host == "www.epicgames.com" && uri.path == "/id/api/redirect") {
                    val directCode = uri.getQueryParameter("authorizationCode") ?: uri.getQueryParameter("code")
                    if (!directCode.isNullOrBlank()) {
                        acceptCode(directCode)
                    } else {
                        view.evaluateJavascript(
                            "(function(){return document.body ? document.body.innerText : '';})()"
                        ) { encoded ->
                            val pageText = runCatching {
                                org.json.JSONTokener(encoded).nextValue() as? String
                            }.getOrNull().orEmpty()
                            val code = runCatching {
                                org.json.JSONObject(pageText).optString("authorizationCode")
                            }.getOrNull()
                            if (!code.isNullOrBlank()) acceptCode(code)
                            else status.text = "Epic returned an unexpected response. Please try again."
                        }
                    }
                }
            }
        }
        webView.loadUrl(EpicAuthManager.loginUrl())
    }

    private fun acceptCode(code: String) {
        if (handlingCode || isFinishing) return
        handlingCode = true
        status.text = "Finishing secure sign-in…"
        webView.visibility = android.view.View.GONE
        executor.execute {
            try {
                val accountName = EpicAuthManager.exchangeAuthorizationCode(this, code)
                runOnUiThread {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    setResult(Activity.RESULT_OK, intent.putExtra("account_name", accountName))
                    finish()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    handlingCode = false
                    webView.visibility = android.view.View.VISIBLE
                    status.text = error.message ?: "Sign-in failed. Please try again."
                }
            }
        }
    }

    override fun onDestroy() {
        webView.stopLoading()
        webView.destroy()
        executor.shutdownNow()
        super.onDestroy()
    }
}
