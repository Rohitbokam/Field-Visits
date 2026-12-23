# Field Visits

A small native Android app for field agents logging shop visits without signal.

## Live app testing

[Open the Android demo in your browser](https://appetize.io/app/b_nbolo77rft6re33paf2mgfrvqq). Start the emulator and follow the test steps below. No local installation is required.

## Run

Open the project in Android Studio. Use JDK 17 or later, Android SDK 35 and an emulator or device running Android 8.0 (API 26) or higher. From the project folder:

```sh
./gradlew installDebug
```

On Windows use `gradlew.bat installDebug`. Launch **Field Visits** on the device. To build only, use `./gradlew assembleDebug`. To run unit tests, use `./gradlew testDebugUnitTest`.

## Try it

1. Turn **Demo connection** off, then log a shop name, outcome and optional note.
2. Close and reopen the app. Today's visit is still present and pending.
3. Tap **Retry unsynced** while offline to see a failed state.
4. Turn the demo connection on. The saved visit syncs; subsequent retries skip it.

The app saves each visit in SQLite before attempting sync. The local demo endpoint stores a copy of each visit and an acknowledgement for the stable visit ID so retries cannot create duplicate receipts. No real server, location permission, account, or Internet connection is needed. The switch controls simulated availability, not the phone's actual network.

**Next:** replace the local endpoint with an authenticated API and use WorkManager to retry in the background when connectivity returns. Add instrumentation tests for app restart and local database migration.
