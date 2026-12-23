# GitHub Actions & APK Deployment Guide

Build your LocalMart Android APK automatically in the cloud using **GitHub Actions Free** — no Android Studio required on your PC.

## 1. Create a GitHub Repository

1. Go to [https://github.com/new](https://github.com/new) and create a new repository (e.g., `localmart-android`).
2. Upload or push this project folder to the `main` branch (ensure `.env` is **never** committed).

## 2. Add Your Supabase Secrets

1. In your GitHub repository, open **Settings → Secrets and variables → Actions**.
2. Add two **Repository secrets**:
   - `SUPABASE_URL`
   - `SUPABASE_ANON_KEY`

*(The workflow in `.github/workflows/android-build.yml` writes these into `.env` securely during the build.)*

## 3. Run the Automatic Build

- Every push to `main`/`master` triggers the build automatically.
- You can also trigger it manually under **Actions → LocalMart Android Build → Run workflow**.

## 4. Download & Install the APK

1. Open the finished workflow run under **Actions**.
2. Scroll to **Artifacts** and download **`LocalMart-debug-apk`**.
3. Extract the ZIP to get `app-debug.apk`.
4. Transfer to your Android phone, open it, and allow **Install unknown apps** for your file manager/browser to install.

## 5. Optional: Signed Release APK

To distribute a signed release APK without exposing passwords in code:
1. Generate a keystore locally (`keytool -genkey -v -keystore upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload`).
2. Base64-encode it and add `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` to GitHub Secrets.
3. Add a signing step running `./gradlew :app:assembleRelease`. Never commit `.jks` files or passwords to Git.

## 6. Updating the App

Commit your changes and push to `main`. GitHub Actions will re-run unit tests and produce a fresh `app-debug.apk` artifact automatically.
