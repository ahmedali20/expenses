package com.ahmed.masrofy;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Telephony;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Base64;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** مصاريفي shell: the live web app in a WebView plus on-device SMS detection. */
public class MainActivity extends Activity {
    static final String APP_URL = "https://ahmedali20.github.io/expenses/";
    static final int REQ_SMS = 101, REQ_FILE = 102, REQ_MIC = 103, REQ_NOTIF = 104;
    static MainActivity current;
    WebView web;
    ValueCallback<Uri[]> fileCallback;
    String pendingYesId = null;
    SpeechRecognizer recognizer;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        current = this;
        Notifier.ensureChannel(this);
        web = new WebView(this);
        setContentView(web, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        if (Build.VERSION.SDK_INT >= 21) s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setBackgroundColor(0xFF161047);
        WebView.setWebContentsDebuggingEnabled(false);

        web.addJavascriptInterface(new SmsBridge(), "MasrofySms");
        web.addJavascriptInterface(new FileBridge(), "MasrofyFile");
        web.addJavascriptInterface(new VoiceBridge(), "MasrofyVoice");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String host = u.getHost();
                if (host != null && (host.endsWith("github.io") || host.endsWith("supabase.co"))) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) {
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (pendingYesId != null) {
                    String id = pendingYesId;
                    pendingYesId = null;
                    v.evaluateJavascript("window.masrofySmsYes && window.masrofySmsYes(" + JSONObject.quote(id) + ")", null);
                } else {
                    v.evaluateJavascript("window.masrofySmsPoll && window.masrofySmsPoll()", null);
                }
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("*/*");
                String[] accept = params == null ? null : params.getAcceptTypes();
                if (accept != null && accept.length > 0 && accept[0] != null && accept[0].toLowerCase().contains("image")) {
                    pick.setType("image/*");
                } else if (accept != null && accept.length > 0 && accept[0] != null && accept[0].contains("json")) {
                    pick.setType("*/*");
                }
                try {
                    startActivityForResult(Intent.createChooser(pick, "اختار الملف"), REQ_FILE);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.grant(request.getResources());
            }
        });

        web.setDownloadListener((url, ua, cd, mime, len) -> {
            if (url != null && url.startsWith("blob:")) {
                String name = nameFromDisposition(cd);
                String js = "(async()=>{try{const r=await fetch('" + url + "');const b=await r.blob();const fr=new FileReader();"
                        + "fr.onload=()=>{const s=String(fr.result);MasrofyFile.saveBase64(" + JSONObject.quote(name) + ","
                        + JSONObject.quote(mime == null ? "application/octet-stream" : mime) + ",s.slice(s.indexOf(',')+1))};"
                        + "fr.readAsDataURL(b)}catch(e){}})()";
                web.evaluateJavascript(js, null);
            } else if (url != null) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                }
            }
        });

        handleIntent(getIntent());
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
        }
        web.loadUrl(APP_URL);
    }

    private static String nameFromDisposition(String cd) {
        if (cd != null) {
            int i = cd.toLowerCase().indexOf("filename=");
            if (i >= 0) {
                String n = cd.substring(i + 9).replace("\"", "").trim();
                if (!n.isEmpty()) return n;
            }
        }
        return "masrofy-" + System.currentTimeMillis();
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String yes = intent.getStringExtra("smsYes");
        if (yes != null) pendingYesId = yes;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
        if (pendingYesId != null && web != null) {
            String id = pendingYesId;
            pendingYesId = null;
            web.evaluateJavascript("window.masrofySmsYes && window.masrofySmsYes(" + JSONObject.quote(id) + ")", null);
        } else if (web != null) {
            web.evaluateJavascript("window.masrofySmsPoll && window.masrofySmsPoll()", null);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.evaluateJavascript("window.masrofySmsPoll && window.masrofySmsPoll()", null);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && web != null && web.canGoBack()) {
            web.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (fileCallback != null) {
                Uri uri = (resultCode == RESULT_OK && data != null && data.getData() != null) ? data.getData() : null;
                fileCallback.onReceiveValue(uri == null ? null : new Uri[]{uri});
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_SMS) {
            SmsQueue.markAsked(this);
            if (web != null) web.evaluateJavascript("window.masrofySmsPoll && window.masrofySmsPoll()", null);
        }
        if (requestCode == REQ_MIC && recognizer == null) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening();
        }
    }

    void toastOnUi(final String text) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, text, Toast.LENGTH_LONG).show());
    }

    // ---------- SMS bridge ----------
    class SmsBridge {
        @JavascriptInterface
        public boolean available() {
            return true;
        }

        @JavascriptInterface
        public String permission() {
            boolean granted = checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
            if (granted) return "granted";
            return SmsQueue.asked(MainActivity.this) ? "denied" : "ask";
        }

        @JavascriptInterface
        public boolean enabled() {
            return SmsQueue.enabled(MainActivity.this);
        }

        @JavascriptInterface
        public void setEnabled(final boolean on) {
            SmsQueue.setEnabled(MainActivity.this, on);
        }

        @JavascriptInterface
        public String pending() {
            return SmsQueue.pending(MainActivity.this).toString();
        }

        @JavascriptInterface
        public int count() {
            return SmsQueue.count(MainActivity.this);
        }

        @JavascriptInterface
        public void consume(String id) {
            if (id != null) SmsQueue.remove(MainActivity.this, id);
        }

        @JavascriptInterface
        public void reject(String id) {
            if (id != null) SmsQueue.reject(MainActivity.this, id);
        }

        @JavascriptInterface
        public void requestPermission() {
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS}, REQ_SMS));
        }

        /** Reads the last N days of inbox SMS and queues any spending ones. Returns how many were added. */
        @JavascriptInterface
        public int scanBacklog(int days) {
            if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return 0;
            int added = 0;
            long since = System.currentTimeMillis() - Math.max(1, days) * 86400000L;
            Cursor c = null;
            try {
                c = getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI,
                        new String[]{Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE},
                        Telephony.Sms.DATE + " >= ?", new String[]{String.valueOf(since)},
                        Telephony.Sms.DATE + " DESC");
                int guard = 0;
                while (c != null && c.moveToNext() && guard++ < 400) {
                    SmsParser.Draft d = SmsParser.parse(c.getString(0), c.getString(1), c.getLong(2));
                    if (d != null && SmsQueue.add(MainActivity.this, d)) added++;
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.close();
            }
            return added;
        }
    }

    // ---------- file bridge ----------
    class FileBridge {
        @JavascriptInterface
        public void saveBase64(String name, String mime, String base64) {
            try {
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                String safe = (name == null || name.trim().isEmpty()) ? "masrofy-" + System.currentTimeMillis() : name.replaceAll("[\\\\/:*?\"<>|]", "_");
                String type = (mime == null || mime.isEmpty()) ? "application/octet-stream" : mime;
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, type);
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (uri == null) throw new IllegalStateException("no uri");
                    OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os == null) throw new IllegalStateException("no stream");
                    os.write(data);
                    os.close();
                } else {
                    File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    if (!dir.exists()) dir.mkdirs();
                    File out = new File(dir, safe);
                    FileOutputStream fos = new FileOutputStream(out);
                    fos.write(data);
                    fos.close();
                }
                toastOnUi("اتحفظ في التنزيلات: " + safe);
            } catch (Exception e) {
                toastOnUi("الملف ما اتحفظش. جرّب تاني.");
            }
        }
    }

    // ---------- voice bridge ----------
    class VoiceBridge {
        @JavascriptInterface
        public boolean available() {
            return SpeechRecognizer.isRecognitionAvailable(MainActivity.this);
        }

        @JavascriptInterface
        public boolean permission() {
            return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public void requestPermission() {
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC));
        }

        @JavascriptInterface
        public void start() {
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
                    return;
                }
                startListening();
            });
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(() -> {
                if (recognizer != null) {
                    recognizer.stopListening();
                }
            });
        }
    }

    void startListening() {
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float rmsdB) { }
            @Override public void onBufferReceived(byte[] buffer) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onError(int error) {
                if (web != null) web.evaluateJavascript("window.masrofyVoiceError && window.masrofyVoiceError(" + error + ")", null);
            }
            @Override public void onResults(Bundle results) {
                ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String text = (list != null && !list.isEmpty()) ? list.get(0) : "";
                if (web != null) web.evaluateJavascript("window.masrofyVoiceResult && window.masrofyVoiceResult(" + JSONObject.quote(text) + ")", null);
            }
            @Override public void onPartialResults(Bundle partialResults) { }
            @Override public void onEvent(int eventType, Bundle params) { }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        recognizer.startListening(i);
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        current = null;
        super.onDestroy();
    }
}
