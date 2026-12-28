# Client Finder

A native Kotlin/Jetpack Compose Android app (Android 7+, minSdk 24) for manually researching local business listings, keeping lead notes, drafting respectful outreach, and creating a single-file HTML website.

## What it does

- Searches a city and category using Nominatim geocoding and OpenStreetMap Overpass. It filters out records with `website` or `contact:website` tags and tries a backup Overpass server if the primary is unavailable. Listings can be incomplete: absence of a website tag does **not** establish that a business has no website.
- Shows only business names, address/phone data present in OpenStreetMap, and a clear “not listed” label where address or phone details are missing.
- Saves leads, statuses, notes, follow-up dates, user settings, per-business message drafts, and website drafts in an on-device Room database.
- Uses Gemini only when the user supplies their own API key. Generated outreach is editable, asks the model not to invent facts, and includes an opt-out. WhatsApp is opened with a prefilled draft; the user reviews and sends it manually.
- Generates and previews a responsive, editable HTML file, and supports saving it with Android’s document picker or sharing the HTML text.

## Build and test

Open the project in Android Studio with JDK 17 and Android SDK Platform 35, or run:

```sh
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
To build it on GitHub, manually run the **Android debug APK** workflow from the repository’s Actions tab and download the `client-finder-debug-apk` artifact.

## Gemini setup (no Firebase required)

1. Create a Gemini API key in [Google AI Studio](https://aistudio.google.com/apikey) and review Google's current terms and free-tier quotas.
2. In Client Finder, open **Settings**, paste the key, and select **Save API key securely**. The app encrypts it with Android Keystore; it is not embedded in the APK or sent to Firebase.
3. Use **Write with Gemini** or **Generate single-file HTML**. Internet access and an available Gemini quota are required.

The app does not use Firebase, a cloud database, or a backend. All lead/settings/draft data stays on this device. Removing the app removes its local database and encrypted API key.

## Responsible data and outreach

Listings are sourced from [OpenStreetMap](https://www.openstreetmap.org/copyright) and subject to the ODbL. Public geocoding/search services can rate-limit or be unavailable. Search is user-initiated, and Nominatim requests are spaced at least one second apart. Results are not verified; independently confirm business details and whether a website exists before contacting anyone. The app does not send automated or bulk WhatsApp messages.

AI output may be inaccurate. Review every message and website before use, verify client-approved facts, and do not treat generated copy as verified business information.
