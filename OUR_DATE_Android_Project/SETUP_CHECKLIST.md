# OUR DATE ♡ setup checklist

## Supabase
- [ ] The SQL setup ran successfully in Supabase SQL Editor.
- [ ] Email/Password authentication is enabled.
- [ ] The previously exposed Supabase secret key has been rotated/revoked.
- [ ] No Supabase secret/service-role key is stored in this project.

## GitHub
- [ ] Extract the project ZIP.
- [ ] Upload the extracted folder contents (including `.github`) to the repository root.
- [ ] Commit to `main`.
- [ ] Open Actions and wait for **Build OUR DATE APK** to succeed.
- [ ] Download `our-date-android-apk` from the workflow run artifacts.

## Android devices
- [ ] Install the APK on the first Android phone.
- [ ] Create one shared account with a working email address and password.
- [ ] Confirm the email if Supabase requires it, then sign in.
- [ ] Install the same APK on the partner's device and sign in with the same credentials.
- [ ] Grant notification permission on both devices.
- [ ] Add the OUR DATE widget to both home screens.
- [ ] Create a test event a few minutes in the future to validate synchronization and widget display.
- [ ] Test one-day-before, event-day and one-hour reminders by creating test events with the relevant settings.
