package com.yitz.fixloop;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;

/**
 * FixLoop: a plain WebView host for https://yitz9340.github.io/fixloop/.
 *
 * 1.3.0 is a measuring build. It does three things beyond hosting the page:
 *  - it puts a green bar across the top of the page, so it is visible at a glance
 *    whether the script this app injects actually ran inside the WebView;
 *  - it posts one "hello" to the receiving end on load, carrying the guard marker,
 *    the service worker state and the size of app.js as fetched fresh, so the answer
 *    can be read on the server even if nobody is looking at the screen;
 *  - it keeps the upload guard: a send with no photo in it is refused out loud, and
 *    a send whose photo the server stored as zero bytes is reported on the screen.
 */
public class MainActivity extends Activity {

    private static final String START_URL = "https://yitz9340.github.io/fixloop/";
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_CAMERA_PERMISSION = 1002;

    private static final String APP_VERSION = "1.3.0";
    private static final String MARKER = "fixloop-guard-" + APP_VERSION + "-active";

    private static final String GUARD_JS = ("(function(){"
        + "var V='__V__';var MARK='__MARK__';"
        + "if(window.__fixloopGuard){return MARK+' (already)';}"
        + "window.__fixloopGuard=true;"
        + "try{"
        + "var b=document.createElement('div');"
        + "b.id='fixloop-guard-banner';"
        + "b.textContent='FixLoop '+V+' - photo guard active';"
        + "b.style.cssText='position:fixed;left:0;right:0;top:0;z-index:2147483647;background:#0b6b3a;color:#ffffff;font:700 15px sans-serif;padding:10px 10px;text-align:center';"
        + "if(document.body){document.body.appendChild(b);}else{document.documentElement.appendChild(b);}"
        + "document.title='FixLoop '+V+' guard active';"
        + "}catch(e){}"
        + "var realFetch=window.fetch;"
        + "window.fetch=function(input,init){"
        + "  init=init||{};"
        + "  var url=(typeof input==='string')?input:((input&&input.url)||'');"
        + "  var method=String(init.method||(input&&input.method)||'GET').toUpperCase();"
        + "  var body=init.body;"
        + "  var hello='';"
        + "  try{var hh=init.headers||{};hello=(hh&&typeof hh.get==='function')?hh.get('x-fixloop-hello'):hh['x-fixloop-hello'];}catch(e){hello='';}"
        + "  var isReport=(method==='POST')&&/\\/report(\\?|$)/.test(url);"
        + "  if(!isReport||hello||!window.FormData||!(body instanceof FormData)){return realFetch.apply(this,arguments);}"
        + "  var photo=null;"
        + "  try{photo=body.get('photo');}catch(e){photo=null;}"
        + "  var size=(photo&&typeof photo!=='string'&&typeof photo.size==='number')?photo.size:0;"
        + "  if(size<=0){"
        + "    alert('The photo is not attached to this send, so nothing was sent. Pick the photo again, or use Save both files and send them yourself.');"
        + "    return Promise.reject(new Error('fixloop: the photo was missing from the upload'));"
        + "  }"
        + "  var key='';"
        + "  try{"
        + "    var h=init.headers||{};"
        + "    if(h&&typeof h.get==='function'){key=h.get('x-fixloop-key')||'';}else if(h){key=h['x-fixloop-key']||'';}"
        + "  }catch(e){key='';}"
        + "  return realFetch.apply(this,arguments).then(function(resp){"
        + "    try{"
        + "      if(resp&&resp.ok&&key){"
        + "        var base=url.split('/report')[0];"
        + "        var copy=resp.clone();"
        + "        copy.json().then(function(p){"
        + "          if(!p||!p.case){return;}"
        + "          var bar=document.getElementById('fixloop-guard-banner');"
        + "          realFetch(base+'/case/'+encodeURIComponent(p.case),{headers:{'x-fixloop-key':key},cache:'no-store'})"
        + "            .then(function(r){return r.json();})"
        + "            .then(function(rec){"
        + "              var kept=(rec&&typeof rec.photoBytes==='number')?rec.photoBytes:'unknown';"
        + "              if(bar){bar.textContent='FixLoop '+V+' - case '+p.case+' - photo bytes kept: '+kept;}"
        + "              if(kept===0){"
        + "                alert('The notes reached us but the photo did not. Case '+p.case+' has no picture in it. Please send it again, or use Save both files and send them yourself.');"
        + "              }"
        + "            }).catch(function(){if(bar){bar.textContent='FixLoop '+V+' - case '+p.case+' - photo bytes kept: unknown';}});"
        + "        }).catch(function(){});"
        + "      }"
        + "    }catch(e){}"
        + "    return resp;"
        + "  });"
        + "};"
        + "return MARK;"
        + "})()").replace("__V__", APP_VERSION).replace("__MARK__", MARKER);

    private static final String HELLO_JS = ("(function(){"
        + "try{"
        + "if(sessionStorage.getItem('fixloopHello')){return 'hello-already';}"
        + "sessionStorage.setItem('fixloopHello','1');"
        + "var cfg=window.FIXLOOP_CONFIG||{};"
        + "if(!cfg.endpoint||!cfg.key){return 'no-config';}"
        + "var send=function(appjs){"
        + "  try{"
        + "    var fd=new FormData();"
        + "    fd.append('what','WRAPPER HELLO __V__');"
        + "    fd.append('where','guard=__MARK__ sw='+((navigator.serviceWorker&&navigator.serviceWorker.controller)?'active':'none')+' appjs='+appjs+' ua='+navigator.userAgent);"
        + "    fd.append('urgency','Low');"
        + "    fd.append('sent_at',new Date().toISOString());"
        + "    fetch(cfg.endpoint,{method:'POST',body:fd,headers:{'x-fixloop-key':cfg.key,'x-fixloop-hello':'1'}});"
        + "  }catch(e){}"
        + "};"
        + "fetch('app.js?probe='+Date.now(),{cache:'no-store'})"
        + "  .then(function(r){return r.text();})"
        + "  .then(function(t){send(t.length);})"
        + "  .catch(function(){send('?');});"
        + "return 'hello-sent';"
        + "}catch(e){return 'hello-error';}"
        + "})()").replace("__V__", APP_VERSION).replace("__MARK__", MARKER);

    private WebView web;
    private ValueCallback<Uri[]> pendingCallback;
    private Uri cameraOutputUri;
    private String injectedMarker = "not-run";

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);

        web = new WebView(this);
        setContentView(web);

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        // The page keeps the picked image in memory and uploads it as one multipart
        // request, so file access stays on.
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        // Nothing is read from the HTTP cache in this build: a stale shell would be a
        // false lead, and the page is small.
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(GUARD_JS, value -> {
                    injectedMarker = value == null ? "null" : value;
                    view.evaluateJavascript(HELLO_JS, null);
                });
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (pendingCallback != null) {
                    pendingCallback.onReceiveValue(null);
                }
                pendingCallback = callback;
                if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA_PERMISSION);
                } else {
                    showChooser();
                }
                return true;
            }
        });

        if (saved == null) {
            web.loadUrl(START_URL);
        } else {
            web.restoreState(saved);
        }
    }

    private Intent pickIntent() {
        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return pick;
    }

    private void showChooser() {
        Intent pick = pickIntent();

        Intent camera = null;
        try {
            File dir = new File(getCacheDir(), "captures");
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("no capture directory");
            }
            File shot = File.createTempFile("shot-", ".jpg", dir);
            cameraOutputUri = FileProvider.getUriForFile(this,
                    getPackageName() + ".fileprovider", shot);
            camera = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
            camera.putExtra(android.provider.MediaStore.EXTRA_OUTPUT, cameraOutputUri);
            camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (IOException e) {
            camera = null;
            cameraOutputUri = null;
        }

        Intent chooser = Intent.createChooser(pick, "Add a photo");
        if (camera != null && camera.resolveActivity(getPackageManager()) != null) {
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{camera});
        }
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(chooser, REQ_FILE_CHOOSER);
        } catch (ActivityNotFoundException e) {
            finishChooser(null);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        if (requestCode == REQ_CAMERA_PERMISSION) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                showChooser();
            } else {
                try {
                    startActivityForResult(Intent.createChooser(pickIntent(), "Add a photo"), REQ_FILE_CHOOSER);
                } catch (ActivityNotFoundException e) {
                    finishChooser(null);
                }
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_FILE_CHOOSER) {
            super.onActivityResult(requestCode, resultCode, data);
            return;
        }
        if (resultCode != RESULT_OK) {
            finishChooser(null);
            return;
        }
        Uri[] result = null;
        if (data != null && data.getData() != null) {
            result = new Uri[]{data.getData()};
        } else if (cameraOutputUri != null) {
            result = new Uri[]{cameraOutputUri};
        }
        finishChooser(result);
    }

    private void finishChooser(Uri[] result) {
        if (pendingCallback != null) {
            pendingCallback.onReceiveValue(result);
            pendingCallback = null;
        }
        cameraOutputUri = null;
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) {
            web.saveState(out);
        }
    }
}
