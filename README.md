# FixLoop for Android

Design by Yitz.

A thin WebView shell around the FixLoop page at https://yitz9340.github.io/fixloop/ .
The page is not copied into the app: it is loaded live, so every change to the site
reaches the phone without reinstalling anything.

- Package: com.yitz.fixloop
- The app hosts the live page in its own WebView, so it does not need Chrome or any
  other browser installed. A Trusted Web Activity was tried first and crashed on launch
  because it needs a Custom Tabs provider.
- File access is ON, and it has to stay on. The page shrinks the picked photo on the
  phone and uploads it as one multipart request. With setAllowFileAccess(false) the
  WebView still showed the photo, because the picker's content grant lets the page read
  it, but the bytes were not there when the request was serialised, so the notes arrived
  with an empty photo part. That was a real bug, not a theory: cases FL-7293YYLROG and
  FL-73J6GFREGK arrived with photoBytes 0, and FL-74MQW7EH1T arrived with 251209 bytes
  once file access was on. Do not remove this setting to tidy up.
- The file input opens a chooser offering the camera and the photo picker. Camera output
  goes through the FileProvider authority com.yitz.fixloop.fileprovider.
- The apk is built and signed on GitHub runners with the ShadowShield release key by
  .github/workflows/release.yml, which is dispatch only, and published as a release asset
  so it can be downloaded without a login.
- Script injected into the page after load does not run on his phone: no injected
  banner, no injected request. The page's own JavaScript does run. So nothing in this
  app may depend on injecting code into the page.
