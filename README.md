# The Paint Rack

Android app from the Wooden Spoon Warriors for tracking miniature paints.

- Photograph a paint label to catalogue it. Text is read on the phone; the app has no internet permission.
- Keep projects with the paints each one needs.
- See one shopping list across all projects, then export or share it.

## Install

Open [Releases](../../releases/latest) on an Android phone (Android 7 or newer), download `PaintRack.apk` and open it. Android asks you to allow installs from your browser the first time.

## Publishing a release

Every push builds the app. A release is published from `main` once these repository secrets exist (Settings, Secrets and variables, Actions):

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | the signing keystore, base64 encoded (key alias `paintrack`) |
| `KEYSTORE_PASSWORD` | its password |

Keep a private backup of the key. Updates only install over the old app if they are signed with the same one. Never commit it.

## Photo reading

Names are matched against `app/src/main/assets/names.js`, mostly Citadel. Other paints can be picked from the text found in the photo, and are recognised from then on.

Not affiliated with or endorsed by Games Workshop.
