package com.zoncam.camera.ui.compress

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import android.view.ViewGroup
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.zoncam.camera.image.GallerySaver
import com.zoncam.camera.image.ImageInfo
import com.zoncam.camera.image.ImageProcessor
import com.zoncam.camera.image.SavedMediaResult
import com.zoncam.camera.image.ZON_WEB_URL
import com.zoncam.camera.image.formatFileSize
import com.zoncam.camera.ui.theme.AirGlassBorder
import com.zoncam.camera.ui.theme.AirRed
import com.zoncam.camera.ui.theme.AirRedBright
import com.zoncam.camera.ui.theme.AirSurfaceElevated
import com.zoncam.camera.ui.theme.AirSurfaceHigh
import com.zoncam.camera.ui.theme.AirTextPrimary
import com.zoncam.camera.ui.theme.AirTextSecondary
import com.zoncam.camera.ui.theme.AmbientGlassBackdrop
import com.zoncam.camera.ui.theme.GlassIconCircle
import com.zoncam.camera.ui.theme.liquidGlass
import com.zoncam.camera.ui.theme.redLiquidGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val BRIDGE_CHUNK_SIZE = 512 * 1024

private class ZonAndroidBridge(
    private val getChunks: () -> List<String>,
    private val getFileName: () -> String,
    private val getMimeType: () -> String,
    private val onInjectionResult: (Boolean, String) -> Unit,
    private val onDownloadDataUrl: (String, String) -> Unit,
) {
    @JavascriptInterface
    fun getChunkCount(): Int = getChunks().size

    @JavascriptInterface
    fun getChunk(index: Int): String = getChunks().getOrElse(index) { "" }

    @JavascriptInterface
    fun getImageFileName(): String = getFileName()

    @JavascriptInterface
    fun getImageMimeType(): String = getMimeType()

    @JavascriptInterface
    fun onImageInjected(success: Boolean, message: String) {
        onInjectionResult(success, message)
    }

    @JavascriptInterface
    fun saveDownloadedDataUrl(dataUrl: String, fileName: String) {
        onDownloadDataUrl(dataUrl, fileName)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ZonWebScreen(
    photo: ImageInfo,
    onBack: () -> Unit,
    onOpenOfflineCompress: () -> Unit,
    onMediaSaved: (SavedMediaResult) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var base64Chunks by remember(photo.file.absolutePath) { mutableStateOf<List<String>>(emptyList()) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageLoading by remember { mutableStateOf(true) }
    var webLoadError by remember { mutableStateOf<String?>(null) }
    var bridgeStatus by remember { mutableStateOf("Preparing photo for 11zon...") }
    var autoInjected by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf<SavedMediaResult?>(null) }
    var lastSavedFileForShare by remember { mutableStateOf<Pair<File, String>?>(null) }

    var pendingFileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var showFileSourceDialog by remember { mutableStateOf(false) }

    val galleryFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val callback = pendingFileChooserCallback
        pendingFileChooserCallback = null
        showFileSourceDialog = false
        if (uri != null) {
            callback?.onReceiveValue(arrayOf(uri))
        } else {
            callback?.onReceiveValue(null)
        }
    }

    // Prepare chunked Base64 of current captured/cropped photo off the main thread
    LaunchedEffect(photo.file.absolutePath) {
        autoInjected = false
        bridgeStatus = "Loading 11zon & preparing photo..."
        val chunks = withContext(Dispatchers.IO) {
            val bytes = photo.file.readBytes()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            encoded.chunked(BRIDGE_CHUNK_SIZE)
        }
        base64Chunks = chunks
    }

    val webViewRef = remember { mutableStateOf<WebView?>(null) }

    fun triggerPhotoInjection(webView: WebView?) {
        if (webView == null || base64Chunks.isEmpty()) return
        bridgeStatus = "Sending photo to 11zon..."
        webView.evaluateJavascript(buildZonInjectionScript(), null)
    }

    fun handleDataUrlDownload(dataUrl: String, suggestedName: String) {
        scope.launch {
            runCatching {
                val parsed = parseDataUrl(dataUrl, suggestedName)
                val saved = GallerySaver.saveBytesToMediaOrDownloads(
                    context = context,
                    bytes = parsed.bytes,
                    fileName = parsed.fileName,
                    mimeType = parsed.mimeType,
                )
                if (parsed.mimeType.startsWith("image/")) {
                    val tempShare = ImageProcessor.createWorkingFile(
                        context,
                        "zon_share",
                        parsed.fileName.substringAfterLast('.', "jpg"),
                    )
                    withContext(Dispatchers.IO) {
                        FileOutputStream(tempShare).use { it.write(parsed.bytes) }
                    }
                    lastSavedFileForShare = tempShare to parsed.mimeType
                }
                saved
            }.onSuccess { saved ->
                savedBanner = saved
                bridgeStatus = "Saved ${saved.displayName} (${formatFileSize(saved.sizeBytes)})"
                onMediaSaved(saved)
            }.onFailure { err ->
                bridgeStatus = "Download save failed: ${err.message}"
            }
        }
    }

    val bridge = remember(photo.file.absolutePath) {
        ZonAndroidBridge(
            getChunks = { base64Chunks },
            getFileName = { GallerySaver.generateTimestampName("airCAM", "jpg") },
            getMimeType = { photo.mimeType },
            onInjectionResult = { success, message ->
                scope.launch(Dispatchers.Main) {
                    autoInjected = success
                    bridgeStatus = message
                }
            },
            onDownloadDataUrl = { dataUrl, fileName ->
                handleDataUrlDownload(dataUrl, fileName)
            },
        )
    }

    val webView = remember {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
        }
    }

    DisposableEffect(webView, bridge) {
        webViewRef.value = webView
        webView.removeJavascriptInterface("ZonBridge")
        webView.addJavascriptInterface(bridge, "ZonBridge")

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                loadProgress = newProgress
                isPageLoading = newProgress < 100
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?,
            ): Boolean {
                pendingFileChooserCallback?.onReceiveValue(null)
                pendingFileChooserCallback = filePathCallback
                showFileSourceDialog = true
                return true
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                webLoadError = null
                isPageLoading = true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                isPageLoading = false
                if (view != null && url?.contains("11zon.com") == true) {
                    view.evaluateJavascript(buildDownloadHookScript(), null)
                    if (!autoInjected && base64Chunks.isNotEmpty()) {
                        triggerPhotoInjection(view)
                    }
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame == true) {
                    webLoadError = error?.description?.toString() ?: "Unable to reach 11zon"
                }
            }
        }

        webView.setDownloadListener(DownloadListener { url, _, contentDisposition, mimeType, _ ->
            if (url.startsWith("data:", ignoreCase = true)) {
                val name = guessDownloadFileName(contentDisposition, mimeType)
                handleDataUrlDownload(url, name)
            } else if (url.startsWith("blob:", ignoreCase = true)) {
                val safeUrl = url.replace("'", "\\'")
                val name = guessDownloadFileName(contentDisposition, mimeType).replace("'", "\\'")
                webView.evaluateJavascript(
                    """
                    (function() {
                      fetch('$safeUrl')
                        .then(function(r) { return r.blob(); })
                        .then(function(blob) {
                          var reader = new FileReader();
                          reader.onloadend = function() {
                            ZonBridge.saveDownloadedDataUrl(reader.result, '$name');
                          };
                          reader.readAsDataURL(blob);
                        });
                    })();
                    """.trimIndent(),
                    null,
                )
            }
        })

        webView.loadUrl(ZON_WEB_URL)

        onDispose {
            pendingFileChooserCallback?.onReceiveValue(null)
            pendingFileChooserCallback = null
            webView.stopLoading()
            webView.destroy()
        }
    }

    // If chunks finish encoding after page already loaded, trigger injection
    LaunchedEffect(base64Chunks, isPageLoading) {
        if (base64Chunks.isNotEmpty() && !isPageLoading && !autoInjected && webLoadError == null) {
            triggerPhotoInjection(webViewRef.value)
        }
    }

    BackHandler {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            onBack()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientGlassBackdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Top Frosted Glass Utility Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .liquidGlass(RoundedCornerShape(28.dp), elevation = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GlassIconCircle(onClick = onBack, size = 40.dp) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = AirTextPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "11zon Image Compressor",
                            color = AirTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = bridgeStatus,
                            color = if (autoInjected) AirRedBright else AirTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .redLiquidGlass(RoundedCornerShape(19.dp), elevation = 4.dp)
                            .clickable(enabled = base64Chunks.isNotEmpty()) {
                                triggerPhotoInjection(webViewRef.value)
                            }
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = "Send photo to 11zon",
                            tint = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Send",
                            color = androidx.compose.ui.graphics.Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    GlassIconCircle(
                        size = 40.dp,
                        onClick = {
                            autoInjected = false
                            webLoadError = null
                            webView.reload()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload 11zon",
                            tint = AirTextPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    GlassIconCircle(size = 40.dp, onClick = onOpenOfflineCompress) {
                        Icon(
                            imageVector = Icons.Rounded.Compress,
                            contentDescription = "Offline compressor",
                            tint = AirRedBright,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                if (isPageLoading) {
                    LinearProgressIndicator(
                        progress = { (loadProgress / 100f).coerceIn(0.05f, 1f) },
                        color = AirRedBright,
                        trackColor = AirSurfaceHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                    )
                }
            }

            // Main WebView or Offline Fallback
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (webLoadError != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = AirRedBright,
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Could not load 11zon Online",
                            color = AirTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = webLoadError ?: "Check internet connection or use Quick Offline Compressor.",
                            color = AirTextSecondary,
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = onOpenOfflineCompress,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                                contentColor = androidx.compose.ui.graphics.Color.White,
                            ),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .redLiquidGlass(RoundedCornerShape(999.dp)),
                        ) {
                            Icon(Icons.Rounded.Compress, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Use Built-in 11zon Offline Compressor", fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                webLoadError = null
                                webView.loadUrl(ZON_WEB_URL)
                            },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, AirGlassBorder),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Text("Retry Loading 11zon", color = AirTextPrimary)
                        }
                    }
                } else {
                    AndroidView(
                        factory = { webView },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Saved confirmation banner when user downloads from 11zon
                val banner = savedBanner
                if (banner != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(14.dp)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = AirSurfaceElevated.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, AirRedBright),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = AirRedBright,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Saved to ${banner.locationLabel}",
                                    color = AirTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Final size: ${formatFileSize(banner.sizeBytes)}",
                                    color = AirRedBright,
                                    fontSize = 11.sp,
                                )
                            }
                            lastSavedFileForShare?.let { (shareFile, mime) ->
                                IconButton(onClick = { GallerySaver.shareImage(context, shareFile, mime) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.IosShare,
                                        contentDescription = "Share compressed photo",
                                        tint = AirTextPrimary,
                                    )
                                }
                            }
                            TextButton(onClick = { savedBanner = null }) {
                                Text("OK", color = AirRedBright, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFileSourceDialog) {
        AlertDialog(
            onDismissRequest = {
                pendingFileChooserCallback?.onReceiveValue(null)
                pendingFileChooserCallback = null
                showFileSourceDialog = false
            },
            title = { Text("Select Image for 11zon") },
            text = {
                Text(
                    "Choose the high-quality photo you just captured/cropped (${formatFileSize(photo.sizeBytes)}) or pick another photo from your gallery.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val callback = pendingFileChooserCallback
                        pendingFileChooserCallback = null
                        showFileSourceDialog = false
                        val uri = runCatching { GallerySaver.getShareUri(context, photo.file) }.getOrNull()
                        callback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AirRed, contentColor = androidx.compose.ui.graphics.Color.White),
                ) {
                    Text("Use Current Photo", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showFileSourceDialog = false
                        galleryFilePicker.launch("image/*")
                    },
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Phone Gallery", color = AirTextPrimary)
                }
            },
        )
    }
}

private data class ParsedDataUrl(
    val bytes: ByteArray,
    val mimeType: String,
    val fileName: String,
)

private fun parseDataUrl(dataUrl: String, fallbackName: String): ParsedDataUrl {
    val commaIdx = dataUrl.indexOf(',')
    if (commaIdx <= 0) {
        return ParsedDataUrl(
            bytes = dataUrl.toByteArray(),
            mimeType = "image/jpeg",
            fileName = fallbackName,
        )
    }
    val header = dataUrl.substring(0, commaIdx)
    val payload = dataUrl.substring(commaIdx + 1)
    val mime = header.removePrefix("data:").substringBefore(';').ifBlank { "image/jpeg" }
    val bytes = Base64.decode(payload, Base64.DEFAULT)
    val ext = when {
        mime.contains("png", true) -> "png"
        mime.contains("webp", true) -> "webp"
        mime.contains("zip", true) -> "zip"
        else -> "jpg"
    }
    val finalName = if (fallbackName.contains('.')) {
        fallbackName
    } else {
        GallerySaver.generateTimestampName("airCAM_11zon", ext)
    }
    return ParsedDataUrl(bytes = bytes, mimeType = mime, fileName = finalName)
}

private fun guessDownloadFileName(contentDisposition: String?, mimeType: String?): String {
    if (!contentDisposition.isNullOrBlank()) {
        val match = Regex("""filename\*?=(?:UTF-8'')?"?([^";]+)""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
        val found = match?.groupValues?.getOrNull(1)?.trim()
        if (!found.isNullOrBlank()) return found
    }
    val ext = when {
        mimeType?.contains("zip", true) == true -> "zip"
        mimeType?.contains("png", true) == true -> "png"
        mimeType?.contains("webp", true) == true -> "webp"
        else -> "jpg"
    }
    return GallerySaver.generateTimestampName("airCAM_11zon", ext)
}

private fun buildDownloadHookScript(): String = """
(function() {
  if (window.__zonDownloadHooked) return;
  window.__zonDownloadHooked = true;

  function forwardBlobToAndroid(blob, filename) {
    try {
      var reader = new FileReader();
      reader.onloadend = function() {
        if (reader.result && window.ZonBridge) {
          ZonBridge.saveDownloadedDataUrl(reader.result, filename || ('airCAM_11zon_' + Date.now() + '.jpg'));
        }
      };
      reader.readAsDataURL(blob);
    } catch (e) {}
  }

  function wrapSaveAs(fn) {
    if (typeof fn !== 'function' || fn.__zonWrapped) return fn;
    var wrapped = function(blob, name) {
      if (blob instanceof Blob) {
        forwardBlobToAndroid(blob, name);
      }
      return fn.apply(this, arguments);
    };
    wrapped.__zonWrapped = true;
    return wrapped;
  }

  if (typeof window.saveAs === 'function') {
    window.saveAs = wrapSaveAs(window.saveAs);
  }
  setInterval(function() {
    if (typeof window.saveAs === 'function' && !window.saveAs.__zonWrapped) {
      window.saveAs = wrapSaveAs(window.saveAs);
    }
  }, 800);

  document.addEventListener('click', function(e) {
    var a = e.target && e.target.closest ? e.target.closest('a') : null;
    if (!a || !a.href) return;
    if (a.href.indexOf('blob:') === 0) {
      var name = a.getAttribute('download') || ('airCAM_11zon_' + Date.now() + '.jpg');
      fetch(a.href).then(function(r) { return r.blob(); }).then(function(blob) {
        forwardBlobToAndroid(blob, name);
      }).catch(function() {});
    } else if (a.href.indexOf('data:') === 0 && window.ZonBridge) {
      var dname = a.getAttribute('download') || ('airCAM_11zon_' + Date.now() + '.jpg');
      ZonBridge.saveDownloadedDataUrl(a.href, dname);
    }
  }, true);
})();
""".trimIndent()

private fun buildZonInjectionScript(): String = """
(function() {
  if (!window.ZonBridge) return;
  var attempts = 0;

  function buildFileFromBridge() {
    var count = ZonBridge.getChunkCount();
    if (!count || count <= 0) return null;
    var parts = [];
    for (var i = 0; i < count; i++) {
      parts.push(ZonBridge.getChunk(i));
    }
    var b64 = parts.join('');
    var bin = atob(b64);
    var len = bin.length;
    var bytes = new Uint8Array(len);
    for (var j = 0; j < len; j++) {
      bytes[j] = bin.charCodeAt(j);
    }
    var mime = ZonBridge.getImageMimeType() || 'image/jpeg';
    var name = ZonBridge.getImageFileName() || ('airCAM_' + Date.now() + '.jpg');
    return new File([bytes], name, { type: mime, lastModified: Date.now() });
  }

  function tryInject() {
    attempts++;
    var input = document.getElementById('zon-file-selection') || document.querySelector('input[type="file"]');
    if (!input) {
      if (attempts < 25) {
        setTimeout(tryInject, 350);
      } else {
        ZonBridge.onImageInjected(false, 'Tap Select Image -> Use Current Photo');
      }
      return;
    }

    try {
      var file = buildFileFromBridge();
      if (!file) {
        ZonBridge.onImageInjected(false, 'Photo not ready yet — tap Send Photo');
        return;
      }
      var dt = new DataTransfer();
      dt.items.add(file);
      input.files = dt.files;
      input.dispatchEvent(new Event('input', { bubbles: true }));
      input.dispatchEvent(new Event('change', { bubbles: true }));

      setTimeout(function() {
        var afterBox = document.getElementById('zon-after-file-container');
        var loaded = afterBox && window.getComputedStyle(afterBox).display !== 'none';
        if (loaded) {
          ZonBridge.onImageInjected(true, 'Photo loaded into 11zon ✓');
        } else if (attempts < 8) {
          setTimeout(tryInject, 700);
        } else {
          ZonBridge.onImageInjected(true, 'Sent to 11zon (or tap Select Image)');
        }
      }, 650);
    } catch (err) {
      ZonBridge.onImageInjected(false, 'Tap Select Image -> Use Current Photo');
    }
  }

  tryInject();
})();
""".trimIndent()
