# QuoteWalls — privacy policy

Last updated: 19 December 2026

QuoteWalls draws posters on your phone. It has no analytics, no advertising, no tracking and no
third-party SDK that collects anything.

## What stays on the device

Everything the app makes: your walls, the ones you saved, your name, your email if you typed one,
the auto-change setting, and the light-mode setting. They live in the app's own private storage and
are removed when you uninstall the app or clear its data.

Exporting a wall writes a PNG to `Pictures/QuoteWalls` on your phone. Sharing a wall hands that file
to whichever app you pick in the share sheet. Neither leaves the device unless you choose an app that
sends it.

## What leaves the device, and only if you sign in

Signing in is optional. Signed out, the app never opens a connection.

If you sign in, QuoteWalls uses Google Firebase Authentication (email and password, or Google Sign-In)
and Cloud Firestore, both operated by Google, under Google's own privacy terms. It stores:

- the email address of your account, and the display name you gave it;
- your saved and made walls, **as their specifications** — the quote, the author, the look — not as
  images. A wall is a few hundred bytes of text; the picture is drawn on the device every time.

Nothing else is sent. There is no usage data, no device identifier, no location.

## Who can read it

Firestore security rules for this project allow a signed-in user to read and write only
`users/{their-own-uid}`. No one else, including the app's author, can read your walls through the app.

## Deleting it

Account → **Delete account** removes the account and every wall stored under it, then signs you out.
It is in the app, without writing to anyone. Signing out without deleting leaves the local library on
your phone and stops the sync.

## Children

The app collects nothing on its own and has no account requirement. It is not directed at children
under 13.

## Changes

If this policy changes, the date at the top changes with it, and the app's release notes say what
changed.

## Contact

Open an issue at <https://github.com/harshit-nimje/QuoteWalls/issues>.
