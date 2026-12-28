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
 */
public class MainActivity extends Activity {

    private static final String START_URL = "https://yitz9340.github.io/fixloop/";
    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_CAMERA_PERMISSION = 1002;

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
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);

        web.setWebViewClient(new WebViewClient());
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

    private void showChooser() {
        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");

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
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                try {
                    startActivityForResult(Intent.createChooser(pick, "Add a photo"), REQ_FILE_CHOOSER);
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
