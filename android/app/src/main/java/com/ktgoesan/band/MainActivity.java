package com.ktgoesan.band;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * KT 텔나라네트웍 괴산점 가망고객 밴드 — 전용 안드로이드 앱.
 *
 * <p>웹 밴드(https://tkfqjf0314-stack.github.io/goesan-band-manager/)를 WebView 로 띄우고,
 * 기본은 화면 캡처를 막되 관리자 모드에서만 허용한다. 사전예약 시각 알람은 앱이 꺼져 있어도 울린다.</p>
 */
public class MainActivity extends Activity {

    private static final String APP_URL = "https://tkfqjf0314-stack.github.io/goesan-band-manager/";
    private static final String APP_HOST = "tkfqjf0314-stack.github.io";
    private static final String APP_PATH = "/goesan-band-manager";
    private static final String UA_SUFFIX = " KTGoesanBandApp/1.0.8";
    private static final String BRIDGE_NAME = "KTBandBridge";
    /** v8.63 — 관리자 지문(생체인증) 다리. 기본은 꺼짐 — 등록한 기기에서만 동작한다. */
    private static final String BIO_BRIDGE_NAME = "KTBiometric";
    private static final String SAVE_FOLDER = "KT괴산점가망고객";
    private static final int REQ_FILE_CHOOSER = 2001;
    private static final int REQ_WRITE_STORAGE = 2002;
    private static final int REQ_NOTIFICATIONS = 2003;
    private static final long BACK_PRESS_WINDOW_MS = 2000L;
    /** 관리자 모드에 들어온 시각(지문 등록은 이 안에서만) */
    private long adminSessionUntil = 0L;

    private WebView webView;
    private ProgressBar progressBar;
    private boolean captureAllowed = false;
    private ValueCallback<Uri[]> pendingFileCallback;
    private Uri pendingCameraUri;
    private long lastBackPressedAt = 0L;
    private boolean askedNotifications = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ── 캡처·화면 녹화·최근 앱 미리보기 원천 차단 (관리자 모드에서만 해제) ──────
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE);

        getWindow().setStatusBarColor(Color.parseColor("#0F4C81"));
        getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        int uiFlags = getWindow().getDecorView().getSystemUiVisibility();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            uiFlags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(uiFlags);

        Notify.createChannels(this);
        AlarmStore.rescheduleAll(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.WHITE);
        root.setFitsSystemWindows(true);

        webView = new WebView(this);
        root.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        progressParams.gravity = Gravity.TOP;
        root.addView(progressBar, progressParams);

        setContentView(root);

        configureWebView();

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(APP_URL);
        }
    }

    // ──────────────────────────────────────────────────────────── WebView 설정

    @SuppressWarnings("deprecation")
    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccess(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setUserAgentString(settings.getUserAgentString() + UA_SUFFIX);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
        CookieManager.getInstance().setAcceptCookie(true);

        webView.addJavascriptInterface(new BandBridge(), BRIDGE_NAME);
        webView.addJavascriptInterface(new BiometricBridge(), BIO_BRIDGE_NAME);
        webView.setWebViewClient(new AppWebViewClient());
        webView.setWebChromeClient(new AppChromeClient());
        webView.setDownloadListener((url, ua, cd, mime, len) -> {
            if (url == null) return;
            if (url.startsWith("data:")) {
                toast("파일 저장은 화면의 내보내기 버튼을 눌러 주세요.");
                return;
            }
            if (url.startsWith("blob:")) {
                toast("파일을 저장하지 못했습니다. 화면을 새로 고친 뒤 다시 시도해 주세요.");
                return;
            }
            openExternally(Uri.parse(url), Intent.ACTION_VIEW, "링크를 열 앱을 찾지 못했습니다.");
        });
        webView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        webView.setBackgroundColor(Color.WHITE);
    }

    /** Blob / data: 다운로드(JSON 내보내기)를 앱 저장 폴더로 넘기는 스크립트. */
    private static final String BRIDGE_JS =
            "(function(){"
            + "if(window.__ktBandHooked){return;}window.__ktBandHooked=true;"
            + "var B=window." + BRIDGE_NAME + ";"
            + "var blobMap={};"
            + "try{var oc=URL.createObjectURL?URL.createObjectURL.bind(URL):null;"
            + "if(oc){URL.createObjectURL=function(o){var u=oc(o);try{if(o&&(o instanceof Blob)){blobMap[u]=o;}}catch(e){}return u;};}}catch(e){}"
            + "function b64(blob,cb){try{var fr=new FileReader();"
            + "fr.onload=function(){var s=String(fr.result||'');var i=s.indexOf(',');cb(i<0?'':s.substring(i+1));};"
            + "fr.onerror=function(){cb('');};fr.readAsDataURL(blob);}catch(e){cb('');}}"
            + "function saveBlob(blob,name){if(!blob||!B||!B.saveFile)return;"
            + "b64(blob,function(d){try{if(!d){if(B.toast)B.toast('파일을 읽지 못했습니다.');return;}"
            + "B.saveFile(name||'download',blob.type||'application/octet-stream',d);}catch(e){}});}"
            + "document.addEventListener('click',function(ev){"
            + "var a=null;try{var el=ev.target;a=(el&&el.closest)?el.closest('a'):null;}catch(e){a=null;}"
            + "if(!a)return;"
            + "var href=a.getAttribute('href')||'';"
            + "if(href.indexOf('blob:')!==0)return;"
            + "var blob=blobMap[href];if(!blob)return;"
            + "ev.preventDefault();ev.stopPropagation();"
            + "var n=a.getAttribute('download')||'download';"
            + "saveBlob(blob,n);"
            + "},true);"
            + "})();";

    // ──────────────────────────────────────────────────────────── 내부 클래스

    private class AppWebViewClient extends WebViewClient {

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return handleUri(request != null ? request.getUrl() : null);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleUri(Uri.parse(url));
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            view.evaluateJavascript(BRIDGE_JS, null);
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request != null && request.isForMainFrame()) {
                showOfflinePage();
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
            showOfflinePage();
        }
    }

    private void showOfflinePage() {
        String html = "<!DOCTYPE html><html lang='ko'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>연결 안 됨</title><style>"
                + "html,body{margin:0;height:100%;background:#f5f7fa;color:#0f172a;"
                + "font-family:-apple-system,BlinkMacSystemFont,'Malgun Gothic',sans-serif;}"
                + ".wrap{min-height:100%;display:flex;flex-direction:column;align-items:center;"
                + "justify-content:center;gap:14px;padding:28px;text-align:center;}"
                + ".logo{width:64px;height:64px;border-radius:18px;background:#0F4C81;color:#fff;"
                + "font-weight:800;font-size:22px;display:flex;align-items:center;"
                + "justify-content:center;letter-spacing:.5px;}"
                + "h1{font-size:18px;margin:4px 0 0;}"
                + "p{margin:0;color:#475569;font-size:14px;line-height:1.55;}"
                + "a.retry{margin-top:10px;display:inline-block;padding:12px 22px;border-radius:999px;"
                + "background:#0F4C81;color:#fff;text-decoration:none;font-weight:700;font-size:15px;}"
                + ".hint{font-size:12px;color:#94a3b8;}"
                + "</style></head><body><div class='wrap'>"
                + "<div class='logo'>kt</div>"
                + "<h1>인터넷에 연결할 수 없습니다</h1>"
                + "<p>KT 텔나라네트웍 괴산점 가망고객 밴드를 불러오지 못했습니다.<br>"
                + "Wi-Fi 또는 데이터 연결을 확인해 주세요.</p>"
                + "<a class='retry' href='" + APP_URL + "'>다시 시도</a>"
                + "<p class='hint'>KT 텔나라네트웍 괴산점</p>"
                + "</div></body></html>";
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
    }

    private class AppChromeClient extends WebChromeClient {

        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            progressBar.setProgress(newProgress);
            progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> filePathCallback,
                                         FileChooserParams params) {
            if (pendingFileCallback != null) {
                pendingFileCallback.onReceiveValue(null);
            }
            pendingFileCallback = filePathCallback;
            pendingCameraUri = null;

            boolean wantsImage = false;
            boolean capture = false;
            try {
                for (String t : params.getAcceptTypes()) {
                    if (t != null && t.toLowerCase(Locale.US).contains("image")) wantsImage = true;
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    capture = params.isCaptureEnabled();
                }
            } catch (Exception ignored) {
            }

            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType(wantsImage ? "image/*" : "*/*");
            if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }

            Intent chooser;
            if (wantsImage) {
                // 앨범에서 고르거나, 그 자리에서 카메라로 찍는다(capture="environment")
                Intent shot = cameraIntent();
                chooser = Intent.createChooser(pick, capture ? "사진 찍기" : "사진 가져오기");
                if (shot != null) chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{shot});
            } else {
                chooser = Intent.createChooser(pick, "파일 선택");
            }

            try {
                startActivityForResult(chooser, REQ_FILE_CHOOSER);
            } catch (ActivityNotFoundException e) {
                // 카메라·파일 앱이 없으면 파일 선택만
                try {
                    startActivityForResult(Intent.createChooser(pick, "파일 선택"), REQ_FILE_CHOOSER);
                } catch (Exception e2) {
                    pendingFileCallback = null;
                    toast("파일을 고를 수 있는 앱을 찾지 못했습니다.");
                    return false;
                }
            }
            return true;
        }
    }

    /** 카메라 앱에 넘길 촬영용 인텐트 — 찍은 사진은 앱 캐시에 저장된다. */
    private Intent cameraIntent() {
        try {
            String name = "cap_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".jpg";
            Uri out = CaptureProvider.uriFor(name);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, out);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("capture", out));
            if (i.resolveActivity(getPackageManager()) == null) {
                return null;
            }
            pendingCameraUri = out;
            return i;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE_CHOOSER) return;

        if (pendingFileCallback == null) return;
        Uri[] result = null;
        if (resultCode == RESULT_OK) {
            List<Uri> uris = new ArrayList<>();
            if (data != null && data.getData() != null) {
                uris.add(data.getData());
            }
            if (data != null && data.getClipData() != null) {
                ClipData clip = data.getClipData();
                for (int i = 0; i < clip.getItemCount(); i++) {
                    Uri u = clip.getItemAt(i).getUri();
                    if (u != null) uris.add(u);
                }
            }
            if (uris.isEmpty() && pendingCameraUri != null && fileHasBytes(pendingCameraUri)) {
                uris.add(pendingCameraUri);   // 카메라로 찍은 사진
            }
            if (!uris.isEmpty()) result = uris.toArray(new Uri[0]);
        }
        pendingFileCallback.onReceiveValue(result);
        pendingFileCallback = null;
        pendingCameraUri = null;
    }

    private boolean fileHasBytes(Uri uri) {
        try (android.content.res.AssetFileDescriptor afd = getContentResolver().openAssetFileDescriptor(uri, "r")) {
            return afd != null && afd.getLength() != 0;
        } catch (Exception e) {
            return false;
        }
    }

    // ──────────────────────────────────────────────────────────── 웹 ↔ 앱 다리

    /** 웹 밴드가 부르는 다리 — window.KTBandBridge */
    public class BandBridge {

        /** 직원 활동 알림 */
        @JavascriptInterface
        public void notify(String title, String body) {
            runOnUiThread(() -> {
                requestNotificationPermissionIfNeeded();
                int id = (int) (System.currentTimeMillis() % 100000);
                Notify.show(MainActivity.this, Notify.CHANNEL_NOW, id, title, body);
            });
        }

        /** 관리자 모드에서만 캡처 허용 — false 면 즉시 다시 가린다 */
        @JavascriptInterface
        public void setCaptureAllowed(final boolean allowed) {
            captureAllowed = allowed;
            runOnUiThread(() -> applyCaptureFlag(allowed));
        }

        @JavascriptInterface
        public boolean isCaptureAllowed() {
            return captureAllowed;
        }

        /** v8.64 — 앱이 지금 캡처를 막고 있는지 웹이 확인한다 (풀렸는지 재시도 판단) */
        @JavascriptInterface
        public String captureInfo() {
            return "{\"secure\":" + (!captureAllowed) + ",\"allowed\":" + captureAllowed + "}";
        }

        /** 사전예약 시각 알람 — 앱이 꺼져 있어도 울린다 */
        @JavascriptInterface
        public void scheduleAlarm(String date, String time, String title, String body) {
            runOnUiThread(() -> {
                requestNotificationPermissionIfNeeded();
                AlarmStore.schedule(MainActivity.this, date, time, title, body);
            });
        }

        @JavascriptInterface
        public void cancelAlarm() {
            // 예약 취소는 웹에서 아직 쓰지 않는다 — 필요해지면 코드로 취소한다
        }

        /** JSON 내보내기 파일 저장 */
        @JavascriptInterface
        public void saveFile(String name, String mime, String base64) {
            try {
                if (base64 == null || base64.isEmpty()) throw new IllegalArgumentException("빈 파일");
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                saveBytes(name, mime, bytes);
            } catch (Exception e) {
                toastAsync("파일을 저장하지 못했습니다: " + e.getMessage());
            }
        }

        @JavascriptInterface
        public void toast(String message) {
            toastAsync(message);
        }

        @JavascriptInterface
        public String appVersion() {
            return "1.0.0";
        }
    }

    private void applyCaptureFlag(boolean allowed) {
        if (allowed) {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    // ──────────────────────────────────────────────────────────── 동작 구현

    private boolean handleUri(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.US);

        if ("http".equals(scheme) || "https".equals(scheme)) {
            String host = uri.getHost();
            String path = uri.getPath();
            boolean inApp = APP_HOST.equalsIgnoreCase(host)
                    && (path == null || path.isEmpty() || path.startsWith(APP_PATH));
            if (inApp) return false;
            openExternally(uri, Intent.ACTION_VIEW, "링크를 열 앱을 찾지 못했습니다.");
            return true;
        }
        if ("tel".equals(scheme)) {
            openExternally(uri, Intent.ACTION_DIAL, "전화 앱을 찾지 못했습니다.");
            return true;
        }
        if ("sms".equals(scheme) || "smsto".equals(scheme) || "mms".equals(scheme)) {
            openExternally(uri, Intent.ACTION_VIEW, "문자 앱을 찾지 못했습니다.");
            return true;
        }
        if ("mailto".equals(scheme)) {
            openExternally(uri, Intent.ACTION_SENDTO, "메일 앱을 찾지 못했습니다.");
            return true;
        }
        if ("blob".equals(scheme) || "data".equals(scheme) || "javascript".equals(scheme)
                || "about".equals(scheme)) {
            return false;
        }
        openExternally(uri, Intent.ACTION_VIEW, "연결된 앱을 찾지 못했습니다.");
        return true;
    }

    private void openExternally(Uri uri, String action, String failMessage) {
        try {
            Intent intent = new Intent(action, uri);
            if (!Intent.ACTION_VIEW.equals(action)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            startActivity(intent);
        } catch (Exception e) {
            toast(failMessage);
        }
    }

    // ────────────────────────────────────────────────── 파일 저장 (Downloads)

    private void saveBytes(String name, String mime, byte[] bytes) {
        final String safeName = sanitizeFileName(
                (name == null || name.trim().isEmpty()) ? "download_" + timestamp() : name);
        final String safeMime = (mime == null || mime.trim().isEmpty())
                ? "application/octet-stream" : mime.trim();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, safeName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, safeMime);
                values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/" + SAVE_FOLDER);
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri target = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (target == null) {
                    toastAsync("저장 위치를 만들지 못했습니다.");
                    return;
                }
                try (OutputStream out = getContentResolver().openOutputStream(target)) {
                    if (out == null) throw new IllegalStateException("저장 통로를 열지 못했습니다.");
                    out.write(bytes);
                    out.flush();
                }
                values.clear();
                values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(target, values, null, null);
                toastAsync("저장했습니다: 다운로드/" + SAVE_FOLDER + "/" + safeName);
            } catch (Exception e) {
                toastAsync("파일을 저장하지 못했습니다: " + e.getMessage());
            }
            return;
        }

        if (checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_WRITE_STORAGE);
            toastAsync("다시 한 번 내보내기를 눌러 주세요(저장 권한 허용).");
            return;
        }
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), SAVE_FOLDER);
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("폴더를 만들지 못했습니다.");
            try (FileOutputStream out = new FileOutputStream(new File(dir, safeName))) {
                out.write(bytes);
                out.flush();
            }
            toastAsync("저장했습니다: 다운로드/" + SAVE_FOLDER + "/" + safeName);
        } catch (Exception e) {
            toastAsync("파일을 저장하지 못했습니다: " + e.getMessage());
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (askedNotifications) return;
        askedNotifications = true;
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        }
    }

    // ────────────────────────────────────────────────── 화면 생명주기

    @Override
    protected void onPause() {
        super.onPause();
        // 뒤로 가면 관리자 모드였어도 최근 앱 미리보기를 다시 가린다
        applyCaptureFlag(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyCaptureFlag(captureAllowed);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackPressedAt < BACK_PRESS_WINDOW_MS) {
            super.onBackPressed();
            return;
        }
        lastBackPressedAt = now;
        toast("한 번 더 누르면 종료됩니다.");
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    // ────────────────────────────────────────────────── 잔심부름

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /**
     * v8.63 — 관리자 모드 지문(생체인증) 다리.
     *
     * <ul>
     *   <li>{@code state()} — 이 기기의 지문 상태(JSON)</li>
     *   <li>{@code prompt(id)} — 지문 확인 창. 결과는 {@code window.__ktBioCb(id, 상태)} 로 돌아온다</li>
     *   <li>{@code enable(id, name)} — 지문 확인을 한 번 통과하면 <b>이 기기에만</b> 등록</li>
     *   <li>{@code disable(id)} — 등록 해제(언제든)</li>
     * </ul>
     */
    public class BiometricBridge {

        @JavascriptInterface
        public String state() {
            try {
                return BiometricGate.stateJson(MainActivity.this);
            } catch (Throwable e) {
                return "{}";
            }
        }

        /** 관리자 PIN 또는 지문으로 관리자 모드에 들어온 직후 웹이 부른다 */
        @JavascriptInterface
        public void markAdminUnlocked() {
            adminSessionUntil = System.currentTimeMillis() + 10 * 60 * 1000L;
        }

        /** 관리자 모드를 잠그면 새 등록만 막는다 — 이미 켠 등록은 그대로 */
        @JavascriptInterface
        public void markAdminLocked() {
            adminSessionUntil = 0L;
        }

        /** 지문으로 관리자 모드 열기 — 등록된 기기에서만 창이 뜬다 */
        @JavascriptInterface
        public void prompt(final String cbId) {
            runOnUiThread(() -> {
                if (!BiometricGate.enabled(MainActivity.this)) {
                    bioResult(cbId, "off");
                    return;
                }
                BiometricGate.prompt(MainActivity.this,
                        "관리자 모드 열기",
                        "등록한 지문으로 관리자 모드를 엽니다",
                        "비밀번호로 열기",
                        code -> bioResult(cbId, BiometricGate.codeText(code)));
            });
        }

        /** 이 기기에서 지문으로 관리자 열기 켜기 — 지문 확인까지 통과해야 저장된다 */
        @JavascriptInterface
        public void enable(final String cbId, final String adminName) {
            runOnUiThread(() -> {
                if (System.currentTimeMillis() > adminSessionUntil) {
                    bioResult(cbId, "locked");
                    return;
                }
                if (!BiometricGate.hardwareReady(MainActivity.this)) {
                    bioResult(cbId, "unavailable");
                    return;
                }
                BiometricGate.prompt(MainActivity.this,
                        "지문으로 관리자 열기 켜기",
                        "이 기기에서 관리자 모드를 지문으로 엽니다 · 지문을 한 번 확인해 주세요",
                        "취소",
                        code -> {
                            if (code == BiometricGate.RESULT_OK) {
                                BiometricGate.markEnabled(MainActivity.this, adminName);
                                bioResult(cbId, "ok");
                            } else {
                                bioResult(cbId, BiometricGate.codeText(code));
                            }
                        });
            });
        }

        /** 이 기기의 지문 등록 해제 */
        @JavascriptInterface
        public void disable(final String cbId) {
            runOnUiThread(() -> {
                BiometricGate.disable(MainActivity.this);
                bioResult(cbId, "off");
            });
        }
    }

    /** 지문 창 결과를 웹으로 돌려준다 — window.__ktBioCb(id, 상태) */
    private void bioResult(final String cbId, final String status) {
        if (cbId == null || !cbId.matches("[A-Za-z0-9_-]{1,40}")) return;
        final String safeStatus = status == null ? "fail" : status.replaceAll("[^a-z]", "");
        final String js = "try{if(window.__ktBioCb){window.__ktBioCb('" + cbId + "','" + safeStatus + "');}}catch(e){}";
        runOnUiThread(() -> {
            if (webView != null) webView.evaluateJavascript(js, null);
        });
    }

    private void toast(String message) {
        runOnUiThread(() -> Toast.makeText(this, message == null ? "" : message, Toast.LENGTH_SHORT).show());
    }

    private void toastAsync(String message) {
        toast(message);
    }

    private static String timestamp() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
    }

    private static String sanitizeFileName(String name) {
        String n = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (n.isEmpty()) n = "download";
        return n.length() > 120 ? n.substring(0, 120) : n;
    }
}
