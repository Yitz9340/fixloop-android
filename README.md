# FixLoop for Android

Design by Yitz.

A thin Android shell around the FixLoop page at https://yitz9340.github.io/fixloop/ .
It is a Trusted Web Activity, so the app opens the real page full screen with no address
bar, and every change to the site reaches the phone without reinstalling anything.

- Package: com.yitz.fixloop
- The site proves the app belongs to it through https://yitz9340.github.io/.well-known/assetlinks.json
- The apk is built and signed on GitHub runners with the ShadowShield release key
  (the build job lives in the Shadow-Shield repository, where the key already is)
- Nothing about a report leaves the phone except the photo and the notes the person sends
