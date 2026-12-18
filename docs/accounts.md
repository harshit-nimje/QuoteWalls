# Accounts and sync

QuoteWalls is local-first. Walls live in SharedPreferences and the whole app works with no account,
no network and no Firebase project. Signing in adds one thing: the same walls on every device.

## What is already built

- **Google sign-in** through the system credential sheet (`CredentialManager` → Google ID token →
  Firebase credential).
- **Email + password** sign-in and account creation, straight against Firebase Auth.
- **Sync** of two collections, `saved` (hearts) and `creations` (walls you made), to Firestore under
  `users/{uid}/…`. Sign-in merges: what is on the phone is pushed, what is on the account is pulled,
  and the union is kept. Nothing is deleted by a sync.
- **Offline**: everything reads and writes local storage first. A sync is a manual "Sync now" (plus
  one automatic run at launch when already signed in).

A wall is stored as its `Spec` (text, author, mood, pattern, texture, seed), not as a PNG. The
renderer is deterministic, so the spec reproduces the picture exactly and costs a few hundred bytes
instead of ten megabytes. Storage is therefore not used yet — add it later if you want shareable
image files.

## What you have to create

You need a Firebase project. I cannot create it for you; the five values below are the only things
the code needs, and until they exist the app runs with accounts switched off and says so.

### 1. Project

1. <https://console.firebase.google.com> → **Add project**. Analytics is optional.
2. In the project: **Add app → Android**.
   - Package name: `com.harshit.quotewalls` (must match exactly).
   - Nickname and debug signing certificate: optional, skip.
3. Skip the `google-services.json` download — this build does not use it. The values are read from
   `local.properties` instead (step 5), which keeps the config out of git and out of CI logs.

### 2. Turn on the sign-in methods

**Authentication → Sign-in method → Get started**, then enable:

- **Email/Password**
- **Google** (set a support email when asked)

### 3. Register your app's fingerprints

Google sign-in checks the signing certificate, so both your keys must be registered under
**Project settings → Your apps → the Android app → Add fingerprint**:

```powershell
# release key
keytool -list -v -keystore quotewalls-release.jks -alias quotewalls | Select-String "SHA1|SHA256"

# debug key, for builds you install from Android Studio
keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android | Select-String "SHA1|SHA256"
```

Add the SHA-1 **and** SHA-256 of each. Without this, Google sign-in fails with
`DEVELOPER_ERROR` / `10:` and no amount of retrying helps.

### 4. Create the database

**Firestore Database → Create database → Production mode**, pick a region near you (for India,
`asia-south1`).

Then **Rules**, paste this and publish:

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /users/{uid}/{document=**} {
      allow read, write: if request.auth != null && request.auth.uid == uid;
    }
  }
}
```

That lets a signed-in person touch only their own documents. Nothing is public.

### 5. Put the five values where the build can see them

**Project settings → General → Your apps → the Android app**, and **Project settings → General**.

Add to `local.properties` at the repo root (gitignored, already in `.gitignore`):

```properties
firebase.apiKey=AIza...
firebase.appId=1:1234567890:android:abcdef123456
firebase.projectId=quotewalls-1234
google.webClientId=1234567890-abcdef.apps.googleusercontent.com
# optional, only if you later use Storage
firebase.storageBucket=quotewalls-1234.appspot.com
```

Where each one comes from:

| key | console location |
|---|---|
| `firebase.apiKey` | `google-services.json` → `client.api_key.current_key`, or Project settings → Web API Key |
| `firebase.appId` | `google-services.json` → `client.client_info.mobilesdk_app_id` |
| `firebase.projectId` | `google-services.json` → `project_info.project_id` |
| `google.webClientId` | **Authentication → Sign-in method → Google → Web SDK configuration → Web client ID** (ends `.apps.googleusercontent.com`). This is *not* the Android client ID. |

`google.webClientId` is the one people get wrong. If Google sign-in opens the sheet and then fails,
it is almost always this value being the Android client ID instead of the web one.

### 6. Rebuild

```powershell
gradlew assembleRelease
```

The account sheet stops saying "Accounts are off in this build" and shows the two sign-in routes.

## Making CI builds carry accounts

The workflow reads the same five values from repository secrets, so release APKs can sign in too.
Add these under **Settings → Secrets and variables → Actions**:

`FB_API_KEY` · `FB_APP_ID` · `FB_PROJECT_ID` · `GOOGLE_WEB_CLIENT_ID` · `FB_BUCKET` (optional)

They are wired into the build step already; an empty secret simply means "not configured".

## Data shape

```
users/{uid}/saved/{uuid}      { spec: "text|author|mood|pattern|texture|seed", at: 1766... }
users/{uid}/creations/{uuid}  { spec: "...", at: 1766... }
```

`{uuid}` is `UUID.nameUUIDFromBytes(spec.encode())`, so pushing the same wall twice updates one
document instead of creating duplicates.

## Known limits

- Sync is manual (a button, plus once at launch). There are no background listeners, so a change
  made on another phone appears after you tap **Sync now**.
- Sign-out leaves the local library in place; it does not wipe the phone.
- Deleting a wall locally does not delete it from the account. Add a tombstone if you want that.
- Accounts are optional by design. Every feature works signed out.
