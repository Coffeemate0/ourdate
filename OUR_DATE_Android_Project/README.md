# OUR DATE ♡ — Android app

A native Kotlin + Jetpack Compose couples planner for Android phones and tablets. Both partners sign into the **same Supabase email/password account**, so their events, budgets, expenses, saved memories and date ideas are stored against the same Supabase Auth user and shared across devices.

## Included in this project

- Email/password sign-in and shared-account creation.
- Shared date/event planner: create, edit, delete, mark complete and select a main event.
- Event-specific reminders: one day before (9:00 AM), event day (9:00 AM; if that would be after the event, one hour before), and one hour before.
- Android home-screen widget with a month calendar, next date tile and main-event tile.
- Monthly PHP budget and shared expense records.
- Text memories and saved date ideas.
- Adaptive Compose navigation and layouts for compact phones and wider tablets.
- Foreground refresh approximately every 30 seconds and background refresh scheduled with WorkManager (Android may defer background work).
- GitHub Actions workflow that builds an APK and uploads it as a workflow artifact.
- Supabase SQL setup in `supabase/our_date_supabase_setup.sql`.

## Supabase configuration

The project has been preconfigured with the Supabase **Project URL** and **publishable key** supplied for this app in the root `gradle.properties` file. A publishable key is intended for client applications; database access must be protected by the Row Level Security (RLS) policies in the SQL setup.

**Never add a Supabase `sb_secret_...` or legacy `service_role` key to this Android project, a GitHub repository, or an APK.** Those credentials are privileged and cannot be kept secret inside a mobile application. The previously shared secret key should be rotated/revoked in the Supabase dashboard.

### One-time Supabase checks

1. In Supabase, open **Authentication → Providers → Email** and make sure Email/Password is enabled.
2. Decide whether email confirmation is enabled. If enabled, the first account must confirm its email before signing in. Use the same email/password on both Android devices.
3. The SQL setup was prepared to support one shared Auth user. If you already ran the supplied SQL in the SQL Editor successfully, do not run it again unless you need to recreate the schema. The file is included at `supabase/our_date_supabase_setup.sql` for reference/recovery.
4. Check **Database → Replication** or the Realtime publication if you later want to enable additional Realtime subscriptions. This starter currently refreshes by polling and WorkManager rather than depending on a Realtime WebSocket connection.

## Create the shared account

1. Install the APK on the first device.
2. Open OUR DATE and choose **Create your shared couple account**.
3. Register one email address and password. Use an email address you can access for confirmation or account recovery.
4. On the partner's device, install the same APK and sign in using that exact same email/password.

Both devices then read and update the same rows because both sessions belong to the same Supabase Auth user. This is intentionally a **single shared login**, not separate partner accounts.

## Build with GitHub

1. Download and extract the project ZIP.
2. Open your GitHub repository, or create a new repository named `our-date-android`.
3. Upload the **contents** of the extracted folder to the repository root. Make sure the `.github/workflows/build-apk.yml` file is included. Do not upload only the ZIP file into the repository.
4. Commit the files to the `main` branch.
5. In GitHub, open **Actions → Build OUR DATE APK**. The workflow starts on the push. You can also choose **Run workflow**.
6. When the run finishes successfully, open the run and download the artifact named `our-date-android-apk`.
7. Extract the artifact ZIP to get `app-debug.apk`, transfer it to the Android device, and install it. Android may ask you to allow installation from that file source.

The workflow uses GitHub-hosted build minutes. GitHub's free quota and current plan limits apply, so this is a free-tier workflow, not a guarantee of unlimited build minutes.

## Current implementation notes / limitations

- **Shared data:** events, budgets, expenses, memories (text notes) and date ideas are stored in Supabase. Same-account devices share them.
- **Sync:** the app refreshes data while open and schedules a background sync at Android WorkManager's minimum periodic interval (15 minutes). Android battery management can defer background runs; updates are not guaranteed to appear instantly while an app is fully backgrounded.
- **Event reminders:** reminders are scheduled locally on each device after it syncs events. Both partners should open the app at least once, sign in, grant notification permission, and keep battery restrictions reasonable. WorkManager reminders are not exact alarms and Android may delay them.
- **Partner-change push alerts:** Firebase Cloud Messaging and a trusted server-side sender are not configured in this starter. The app's data refreshes automatically, but it does not yet send a dedicated push notification every time the other partner changes a record.
- **Memories:** this version saves text memories. Photo upload/gallery display is not yet implemented, although the SQL schema includes a private Storage bucket for future photo support.
- **APK signing:** the workflow currently builds a debug APK for straightforward first installation/testing. GitHub-hosted runners can generate different debug signing certificates on separate runs, so later debug APKs may not install as in-place updates over an earlier debug build. Before distributing long-term updates, create a private release keystore and configure a signed release workflow; never commit the keystore or its passwords to the repository.
- **Secrets:** only the Supabase project URL and publishable key are included. Never put the secret/service-role key in this project.

## Design direction

Deep navy `#082052`, warm ivory `#F8F0E5`, soft blue and blush-pink tiles, rounded solid cards, subtle shadows and restrained highlights. The widget is designed as a wide tile: monthly calendar on the left, next date on the upper right, main event on the lower right.
