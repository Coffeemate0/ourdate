# Optional: stable signed APK updates

The GitHub workflow always builds a debug APK for the first test installation. A debug APK is fine for testing, but GitHub-hosted runners may generate a different debug signing certificate on later runs. For repeat installs without uninstalling, set up a private release keystore once and store its values as GitHub Actions secrets.

## 1. Generate a release keystore on Windows

Open PowerShell in a private folder (not inside the repository) and run:

```powershell
keytool -genkeypair -v -keystore our-date-release.jks -alias ourdate -keyalg RSA -keysize 2048 -validity 10000
```

Choose strong passwords and keep a secure offline backup of `our-date-release.jks` and the passwords. Losing this key can prevent updates from installing over the existing signed app.

## 2. Convert the keystore to Base64

In PowerShell, in the folder containing the keystore:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("our-date-release.jks")) | Set-Clipboard
```

## 3. Add GitHub Actions secrets

In the GitHub repository, open **Settings → Secrets and variables → Actions → New repository secret** and create:

- `ANDROID_KEYSTORE_BASE64` — paste the Base64 text copied in step 2.
- `ANDROID_KEYSTORE_PASSWORD` — the keystore password.
- `ANDROID_KEY_ALIAS` — `ourdate` (or the alias you selected).
- `ANDROID_KEY_PASSWORD` — the key password.

Never commit the `.jks` file or passwords to the repository. The project `.gitignore` excludes `.jks` files.

## 4. Build signed updates

Run the GitHub Actions workflow again. It will still upload the debug APK and will additionally upload `our-date-android-release-apk` when all four secrets are present. Install the signed release APK for normal use and use the same keystore for every later release.

The first signed release has a different signature from a debug APK. If you already installed the debug APK, uninstall that debug build before installing the first signed release. Your shared events and budgets remain in Supabase; sign in again after reinstalling.

## 5. Version future app releases

Before a later signed release, increase `versionCode` in `app/build.gradle.kts` (for example, 1 → 2) and update `versionName` (for example, 1.0.0 → 1.0.1). Android requires an installed app to be updated with a higher version code. Keep the same release keystore for every version.
