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
 * No dependency on any installed browser. The file input on the page is wired to a
 * chooser that offers the camera and the file picker, and the result is handed back.
 *
 * The page shrinks the picked image on the phone and uploads it as one multipart
 * request together with the notes. File access stays on so the WebView can read what
 * it was given and put the bytes into that request. An upload guard is injected on
 * every page load so a send that would drop the photo fails loudly instead of
 * arriving as notes with no picture.
 */
public class MainActivity extends Activity {

    private static final String START_URL = "https://yitz9340.github.io/fixloop/";
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_CAMERA_PERMISSION = 1002;

    /**
     * Runs inside the page before anything else can send. It checks the photo is really
     * in the outgoing request, and after the receiving end answers it asks that end how
     * many bytes of photo it stored. If the answer is zero, the user is told plainly
     * that the notes arrived without the picture.
     */
    private static final String UPLOAD_GUARD = "(function(){"
        + "if(window.__fixloopGuard){return;}window.__fixloopGuard=true;"
        + "var realFetch=window.fetch;"
        + "window.fetch=function(input,init){"
        + "  init=init||{};"
        + "  var url=(typeof input==='string')?input:((input&&input.url)||'');"
        + "  var method=String(init.method||(input&&input.method)||'GET').toUpperCase();"
        + "  var body=init.body;"
        + "  var isReport=(method==='POST')&&/\\/report(\\?|$)/.test(url);"
        + "  if(!isReport||!window.FormData||!(body instanceof FormData)){return realFetch.apply(this,arguments);}"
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
        + "          realFetch(base+'/case/'+encodeURIComponent(p.case),{headers:{'x-fixloop-key':key},cache:'no-store'})"
        + "            .then(function(r){return r.json();})"
        + "            .then(function(rec){"
        + "              if(rec&&typeof rec.photoBytes==='number'&&rec.photoBytes===0){"
        + "                alert('The notes reached us but the photo did not. Case '+p.case+' has no picture in it. Please send it again, or use Save both files and send them yourself.');"
        + "              }"
        + "            }).catch(function(){});"
        + "        }).catch(function(){});"
        + "      }"
        + "    }catch(e){}"
        + "    return resp;"
        + "  });"
        + "};"
        + "})();";

    private WebView web;
    private ValueCallback<Uri[]> pendingCallback;
    private Uri cameraOutputUri;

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
        // request. With file access off the WebView can hand back a photo it cannot
        // then read, which sends the notes and drops the picture, so it stays on.
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(UPLOAD_GUARD, null);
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
                // No camera permission: still let the file picker through.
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
