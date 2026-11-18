# MyVPN Android App (GitHub Cloud APK Builder)

This repository contains a complete Android VPN client built with `android.net.VpnService` and Jetpack Compose, pre-configured with **GitHub Actions** to automatically build an installable `.apk` in the cloud.

## How to Install on Your Android Phone via GitHub

1. **Create a new GitHub repository** and push or upload all files from this folder (including the `.github/workflows/android-apk.yml` file).
2. Open the **Actions** tab in your GitHub repository. The **Build & Release Android APK** workflow will run automatically (takes ~2–3 minutes).
3. Once the workflow finishes with a green checkmark:
   - Open your repository's **Releases** section on your Android phone (via mobile browser or the GitHub Android app).
   - Tap **`MyVPN-debug.apk`** under **Assets** to download the APK directly to your phone.
   - Tap the downloaded `.apk` notification and allow installation from your browser/GitHub app when prompted by Android.
