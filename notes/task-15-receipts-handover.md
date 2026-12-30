# Task 15 hand-over: receipt reader

Committed on `main`, not pushed. **Nothing was compiled or tested**, the new tests included: the code was only read
closely. One new library (ML Kit's text reader, model inside the app). No new permission. The database is still
version 3: nothing about a photo is in a table or a backup.

## What is where

- `receipt/CameraFiles`: the one private cache file the camera writes to, and its `FileProvider`
  (`res/xml/camera_paths.xml`).
- `receipt/ReceiptController`: from the camera or picker to "here is what was read". Held by the application.
- `receipt/ReceiptReader` (the interface, `PrintedText`), `MlKitReader`, `Upright` (turning and scaling).
- `receipt/Understand`: the rules, from lines with positions to amounts, dates, shop, fee and wallet. Plain Kotlin.
- `receipt/ReceiptCard`: what was read into a `LogCard`, and what `PhotoRead` remembers.
- `receipt/PhotoNotes`, `ReceiptDialogs`: what is said on the card, and "Reading…".
- The launchers are in `MainActivity`, the camera button in `log/LogBar`, the form opens from `GamachanApp`.
- Tests: `ManifestTest`, and `receipt/` under `app/src/test`. `MoneyShownTest` lists the two new files.

## No internet, no usage data

The manifest removes `INTERNET` and `ACCESS_NETWORK_STATE`, and Google data transport's `TransportBackendDiscovery`,
`JobInfoSchedulerService` and `AlarmManagerSchedulerBroadcastReceiver`.

What was checked, by reading only: Google's ML Kit pages (the bundled model is ready without a download; ML Kit
collects device, app, per-installation and speed figures), and the public source of data transport (with no
discovery service there is no place to send to, so an event is neither stored nor scheduled).

**What could not be checked**, because ML Kit's own code is closed and nothing was downloaded:

- Whether ML Kit also hands usage figures to Google Play services (class names like `TelemetryLogging` or
  `ClearcutLogger`). Play services has internet access of its own, which this app's permissions do not limit.
- Whether any ML Kit code asks about the network, which would fail without `ACCESS_NETWORK_STATE`.
- Whether reading really works with the three transport parts gone. Only reasoned from source.
- Whether the library's own manifests add anything else. `ManifestTest` catches permissions.
- The source read was data transport's newest; the build takes 2.2.6 and 2.3.3.

## Choices made

- The camera button sits beside Send and offers "Take a photo" and "Choose a picture".
- A receipt is always one **expense**. Category and account are suggested as the log bar does. A GCash or Maya
  screen suggests that wallet's account.
- Two possible totals: both offered, neither chosen. A date like 03/04: "Which date?". Save waits for both.
- A written month comes first (Philippine habit) when both readings are possible.
- A fee is inside the amount. Switching to a transfer between money accounts moves it into the fee box, and back.
- A photo card leaves what is typed in the log bar alone. Closing it asks first.
- The picture is read at no more than 5 million pixels and 4,096 on the long side.

## Known limits

- The rules were made from invented receipts. Real ones will find gaps.
- A "you have received money" screen is read as an expense, and so is a transfer between one's own accounts. The
  type has to be changed by hand.
- Dates more than two years old are ignored. A total without centavos counts only beside "amount due" and the like,
  or a fare.
- The shop is the first name-like row near the top; a logo is not read. The bank a transfer left is not guessed.
- The card's amount, date and shop are held like typed fields in Android's saved state (memory). The rest of the
  text is not held.
- The discard question says "what you typed" for a photo card too.
- Cancel drops the answer; ML Kit itself cannot be stopped half way.

## What the first build downloads for this library

Ask the owner first. Google's part is about **21 MB**, most of it one file:

| File (group:name:version) | KB |
| --- | --- |
| com.google.mlkit:text-recognition-bundled-common:17.0.0 | 17,540 |
| com.google.mlkit:text-recognition:16.0.1 | 1,351 |
| com.google.android.gms:play-services-base:18.5.0 | 429 |
| com.google.android.gms:play-services-mlkit-text-recognition-common:19.1.0 | 428 |
| com.google.mlkit:common:18.11.0 | 424 |
| com.google.android.gms:play-services-basement:18.4.0 | 280 |
| com.google.mlkit:vision-common:17.3.0 | 263 |
| com.google.android.datatransport:transport-runtime:2.2.6 | 96 |
| com.google.android.gms:play-services-tasks:18.2.0 | 79 |
| com.google.android.gms:play-services-mlkit-text-recognition:19.0.1 | 76 |
| com.google.mlkit:vision-interfaces:16.3.0 | 72 |
| com.google.android.datatransport:transport-backend-cct:2.3.3 | 35 |
| com.google.firebase:firebase-components:16.1.0 | 30 |
| com.google.android.odml:image:1.0.0-beta1 | 23 |
| com.google.firebase:firebase-encoders:16.1.0 | 17 |
| com.google.firebase:firebase-encoders-json:17.1.0 | 9 |
| com.google.android.datatransport:transport-api:2.2.1 | 5 |
| com.google.guava:listenablefuture:1.0 | 3 |
| javax.inject:javax.inject:1 | 2 |
| com.google.firebase:firebase-annotations:16.0.0 | 1 |

It also asks for these, about 7 MB at most. Where the app already has a newer one, Gradle takes the newer, so many of
these versions will not be fetched. Each file comes with a small listing (POM) too.

- `androidx.`: activity 1.6.0, annotation 1.3.0, annotation-experimental 1.3.0, appcompat and appcompat-resources
  1.6.1 (1.2 MB together), arch.core common and runtime 2.1.0, asynclayoutinflater 1.0.0, collection 1.1.0,
  concurrent-futures 1.0.0, coordinatorlayout 1.0.0, core 1.9.0 (1.1 MB), core-ktx 1.8.0, cursoradapter,
  customview, documentfile, drawerlayout, interpolator, legacy-support-core-ui, legacy-support-core-utils, loader,
  localbroadcastmanager, print, slidingpanelayout, swiperefreshlayout, viewpager (all 1.0.0), emoji2 and
  emoji2-views-helper 1.2.0, exifinterface 1.0.0, fragment 1.3.6, lifecycle common, livedata-core, runtime,
  viewmodel, viewmodel-savedstate 2.5.1, livedata 2.0.0, process 2.4.1, resourceinspection-annotation 1.0.1,
  savedstate 1.2.0, startup-runtime 1.1.1, tracing 1.0.0, vectordrawable and vectordrawable-animated 1.1.0,
  versionedparcelable 1.1.1
- Kotlin: stdlib and stdlib-common 1.7.10, stdlib-jdk7 and jdk8 1.6.0, annotations 13.0, coroutines core and android
  1.6.1

The app itself should grow by roughly 4 MB for each of the two processor kinds (Google's figure).

## To check in the first build

1. Compile and all tests.
2. The **built APK**, debug and release: `aapt2 dump permissions` shows no `INTERNET` or `ACCESS_NETWORK_STATE`, and
   the merged manifest has none of the three transport parts. `ManifestTest` only sees the debug manifest.
3. Search the downloaded ML Kit classes for `TelemetryLogging` and `Clearcut` (first open question).
4. **In airplane mode**, read a printed receipt and a wallet screenshot. Watch the log for errors from ML Kit or data
   transport.
5. A portrait photo is read the right way up; a very large one does not run out of memory.
6. Camera: take a photo, back out, stay over 30 seconds so the lock comes, rotate while reading, cancel. The cache
   `camera` folder is empty afterwards each time.
7. Choose a picture on Android 10, where Android's file picker stands in for the photo picker.
8. A few real receipts on the owner's phone. Keep them out of the repository.

## Open questions, with a recommended answer

- **What if ML Kit passes usage figures to Play services?** Ask the owner before task 16. Recommended: if it cannot
  be taken out in the manifest, say plainly what it sends, and let the owner choose between keeping it and dropping
  the reader. Another reader would be a new library.
- Should money received be read as income? No for now; wait and see how often it comes up.
- Should `DECISIONS.md` record that the reader's internet permission and usage sender are removed? Yes.
