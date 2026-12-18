ClipPilot v5

TWO WAYS TO USE IT
1. Browser / home-screen web app: upload the dist/ folder to app.netlify.com/drop, open the link on your phone,
   then Add to Home screen. Gemini and YouTube steps: backend/SETUP.txt
2. Android app WITH the home-screen widget and reminders while the app is closed: follow android/BUILD-APK.txt (free, built in the cloud by GitHub).

WHAT IS IN THE FOLDER
dist/      the built web app (this is what gets uploaded or bundled into the APK)
android/   the Android app: WebView shell + home-screen widget (Kotlin)
.github/   the free cloud build that makes the APK
backend/   optional Cloudflare Worker for Secure Gemini mode
tests/     automated tests (node)

Rebuild dist after editing the web source: npm i esbuild, then node build.mjs
Worker (Secure mode): edit prompts.js or backend/worker.src.js, then node backend/build.js
Tests: node tests/test.js, tests/prompts.test.js, tests/yt.test.js, tests/worker.test.mjs
