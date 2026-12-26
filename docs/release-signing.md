# ProfitLens Android release signing

The repository contains a GitHub Actions workflow that builds a signed Android release APK and Play Store AAB. The signing key is intentionally not stored in Git.

## Google Play developer account (separate from the keystore)

To publish ProfitLens on Google Play, register at [Google Play Console](https://play.google.com/console/signup). Google currently charges a one-time US$25 registration fee. You must be at least 18, accept the Developer Distribution Agreement, choose Personal or Organization, and complete the identity verification requested for that account. Personal accounts created after 13 November 2023 must complete a closed test with at least 12 opted-in testers continuously for 14 days before applying for production access. Google may also require Android-device verification for personal accounts.

The Play Console registration does not create the signing keystore. The keystore below is an upload key for signing the release AAB/APK. During the first Play upload, Play App Signing can manage the app-signing key separately.

## One-time setup

1. Create an upload keystore on a trusted Windows computer. Keep the file in a backed-up, private location and do not commit it:
   ```powershell
   keytool -genkeypair -v -keystore profitlens-upload.jks -keyalg RSA -keysize 4096 -validity 10000 -alias profitlens
   ```
   Choose and securely record the keystore password, key alias and key password. Losing this keystore can prevent future updates from being signed with the same upload identity.
2. Convert the keystore to Base64 in PowerShell and copy the result:
   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\private\profitlens-upload.jks")) | Set-Clipboard
   ```
   Replace the example path with the actual private path.
3. In GitHub, open **Settings → Secrets and variables → Actions** for this repository and add these repository secrets:
   - `ANDROID_KEYSTORE_BASE64`: the Base64 text copied in step 2
   - `ANDROID_KEYSTORE_PASSWORD`: keystore password
   - `ANDROID_KEY_ALIAS`: key alias (for the command above, `profitlens`)
   - `ANDROID_KEY_PASSWORD`: key password
4. The workflow is currently in the ProfitLens feature branch. It becomes available in **Actions → Android Signed Release → Run workflow** after the existing pull-request chain is merged into the default `main` branch. The merge order is PR #1, then PR #2, then PR #3. Each pull request must have a successful CI result before it is merged.
5. After it appears in Actions, select the release branch and run the workflow.

The workflow validates the signing secrets, runs Android unit tests, then creates both a signed APK and a signed AAB. Download the `profitlens-signed-release` artifact from the successful run.

## Security

- Never paste the keystore, passwords, Base64 keystore data, or private signing material into ChatGPT, issues, commits, or logs.
- Keep at least two secure backups of the keystore and its passwords.
- The workflow uses GitHub Actions secrets and a temporary runner file. It does not write signing material into the repository.
- The app's Supabase publishable key is not a signing secret. Never add a Supabase service-role key to Android.
- Keep the same `applicationId` and upload keystore for future updates. Increment `versionCode` for each Play Store release.
- The current app version remains 1.1.0 / versionCode 2; do not treat this as a final public release until real-device authentication, sync and marketplace tests are complete.
