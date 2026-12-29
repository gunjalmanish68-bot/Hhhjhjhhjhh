# Voxa

Schedule automatic AI voice & video calls, create up to 20 custom agents (Friend, Company, Coach, Tutor, Developer, Support & more), delegate tasks with actionable checklists, and keep full conversation history.

## Get Your Direct APK Download Link (GitHub)

This repository includes:
- `.github/workflows/build-apk.yml` — automatically builds **`Voxa.apk`** and publishes it to your repo's **`latest`** GitHub Release on every push to `main` (or manual run under **Actions**).
- `docs/index.html` — a clean download page that shows a one-tap **Download Voxa.apk** button pointing straight to your direct APK release link.

### 3 Quick Steps
1. **Sync this project to GitHub** using the **GitHub** button in AI Studio.
2. Wait ~2–4 minutes for the **Build & Publish Voxa APK** workflow under your repo's **Actions** tab to finish.
3. Enable **GitHub Pages**: go to **Settings → Pages → Build and deployment**, choose **Deploy from a branch**, select **`main`** and folder **`/docs`**, and click **Save**.

Once enabled:
- **Download page link:** `https://<your-username>.github.io/<your-repo>/`
- **Direct APK file link:** `https://github.com/<your-username>/<your-repo>/releases/download/latest/Voxa.apk`

> **Tip for Google Sign-In:** To ensure Google Sign-In inside the GitHub-built APK matches your Firebase certificate, either add the SHA-1 printed in the GitHub Actions log to Firebase Console, or export your `debug.keystore` as a base64 GitHub Actions Secret named `DEBUG_KEYSTORE_BASE64`. You can also export a signed APK directly from AI Studio's Settings menu.
