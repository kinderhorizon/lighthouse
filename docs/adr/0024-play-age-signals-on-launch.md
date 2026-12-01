# ADR 0024: Requesting the age range from Google Play on launch (Android)

Status: Proposed (2026-12-01). Built; not yet released.

Relates to: ADR 0002 (no automatic telemetry; nothing leaves the device),
ADR 0016 (Android-only platform code in MainActivity, no iOS counterpart).

## Context

California's Digital Age Assurance Act (AB 1043) is in force from
2027-01-01. Published law-firm summaries read it as requiring every app
developer to request an age-bracket signal from the operating system or app
store when the app is downloaded and launched. For installs made before
2027-01-01, the request must be made by 2027-07-01. A signal the developer
receives counts as actual knowledge of the user's age, and it must not be
shared with third parties.

Brazil's Digital ECA asks apps aimed at or likely to be used by children and
adolescents to take in age range data from the app store. Google says that
from January 2027 Play returns age information on a mandatory basis for users
in California and Brazil, through the Play Age Signals API
(`com.google.android.play:age-signals`, version 0.0.6, November 2026). Play
does not require developers to call the API; deciding how the laws apply is
the developer's job.

Lighthouse is free, has no purchases, no accounts and no ads, works the same
for every age, and promises that nothing a family creates leaves the device
(ADR 0002). It has no use for an age. So the only goal is to MAKE the
request, invisibly, and change nothing else.

The API (0.0.6), as Google documents it:

1. `getApplicableAgeFeatures()` returns `MANDATORY_SHARING` only for users in
   regions whose laws require the store to share age. Everyone else gets an
   empty set.
2. `requestAgeSignalsAccess(activity)` returns `SHARED`, `NOT_SHARED` or
   `VERIFICATION_REQUIRED`. In regions where sharing is the user's choice,
   and the user's Play setting is "Ask before sharing" (the default), this
   call shows Play's own "share your age" prompt.
3. `checkAgeSignals()` returns the range (`ageLower`, `ageUpper`) and its
   source.

## Decision

### 1. Ask once per fresh launch, only where a law makes Play share

`MainActivity.onCreate`, on a fresh start only (`savedInstanceState == null`,
so a recreated activity does not ask again), hands off to
`AgeSignalRequest.startOnLaunch`. That posts the work to run after the launch
has finished, so it never delays startup, and then:

1. calls `getApplicableAgeFeatures()` for everyone;
2. ONLY if the result contains `MANDATORY_SHARING`, calls
   `requestAgeSignalsAccess()` with the activity;
3. ONLY if the status is `SHARED`, calls `checkAgeSignals()`.

For everyone without `MANDATORY_SHARING`, nothing happens after step 1.

### 2. No prompt, ever

The gate in step 2 exists so the call that CAN show a prompt is made only
where Play shows none:

- For users in US states with these laws, Google's documentation says the
  in-app prompt is not triggered; Play asks the user to verify, if needed,
  inside the Play Store app instead.
- Google Play Help ("About age range sharing on Google Play") says that in
  regions that require Play to share age ranges, the user's sharing setting
  is set to "Always share" and cannot be changed, and the API documentation
  says that with "Always share" the prompt is not shown. That covers Brazil
  and any other mandatory region.
- Outside those regions the request is never made, so Play's opt-in prompt,
  which would mean nothing to a child and change nothing in the app, cannot
  appear.

Lighthouse shows no UI of its own for this: no message, no "update the Play
Store", no retry.

### 3. The answer is discarded

Lighthouse works the same for every age, so there is nothing to do with the
answer:

- the result of `checkAgeSignals()` is never read;
- nothing is stored (no database, preferences, file or crash log), sent
  anywhere, passed to Dart, or acted on;
- a debuggable build logs one line, `age signal requested: status=<status>`,
  naming the status or error code only, never an age value. A release build
  logs nothing.

This also keeps within Google's terms for the API, which allow its data to be
used only to provide age-appropriate experiences in compliance with laws, and
never for advertising, marketing, profiling or analytics.

ADR 0002 holds: the request is a call to the Play Store app on the same
device. Lighthouse transmits nothing; whatever Play does to answer is Play's
own processing under its terms (Google states the client library collects no
data).

### 4. Fail silently

One attempt per launch. Any error (for example `APP_NOT_OWNED` for a
sideloaded or debug build, `PLAY_STORE_NOT_FOUND`, `NETWORK_ERROR`,
`DEVICE_NOT_SUPPORTED`), and any exception, is swallowed; nothing can throw
into the app. Only a weak reference to the activity is kept, and once it is
finishing or gone no access request is made.

### 5. Android only

Everything lives in the Android host (`AgeSignalRequest.kt` next to
`MainActivity.kt`): no platform channel, no Dart change. iOS is deliberately
out of scope for now: Apple's Declared Age Range API may show the user a
prompt, which this decision rules out on Android, so the iOS decision is
pending.

## Consequences

- Where a law requires it, every fresh launch of an installed update makes
  the request, which is what the law asks for. Nothing changes for anyone in
  the app.
- The request only happens on devices running a version with this change, so
  the release timing matters: new installs from 2027-01-01, and existing
  installs by 2027-07-01 (California).
- Play Console needs no change. Its Age signals page (custom age ranges,
  significant change notices) is not used; custom age ranges must not be set.
- The Data safety form needs no change: the library collects nothing and the
  app transmits nothing (`docs/privacy/app-data-inventory.md`, A and E).
- The hosted privacy page gets a short "Age range from Google Play (Android
  only)" section.
- The APK gains the library and its two dependencies (Play services basement
  and tasks, Play core common) and two non-exported Play wrapper activities.
  No permission is added.

## Re-review triggers

- Google documents a prompt for any `MANDATORY_SHARING` user, or changes what
  `MANDATORY_SHARING` means.
- Google retires 0.0.6 (`SDK_VERSION_OUTDATED`): the request would then fail
  silently every time, so the library must be updated.
- Lighthouse adds anything that depends on age (age-restricted content,
  purchases, accounts, ads, sharing with others), or an obligation arises to
  notify Play of significant changes: the answer would then have to be used.
- Legal advice says discarding the answer is not enough, or that another law
  (other US states, for example Texas or Alabama, or another country) asks for
  more.
- The iOS decision on Apple's Declared Age Range API.

## Testing

- `android/app/src/test/kotlin/org/kinderhorizon/lighthouse/AgeSignalRequestTest.kt`
  (JVM unit test, run with `./gradlew :app:testDebugUnitTest` in `android/`),
  against Play's `FakeAgeSignalsManager`: no features means no access
  request; `NOT_SHARED` and `VERIFICATION_REQUIRED` mean no age check;
  `SHARED` means one age check and no age value in the log; no access request
  once the activity is gone; errors from each call, a throwing manager and a
  throwing logger are all swallowed.
- A sideloaded debug build on an emulator with the Play Store (Android 15)
  starts and works normally. Play answered the first call with an empty set,
  so the log shows `age signal requested: status=not_applicable`, no further
  call is made and nothing appears on screen. (Google documents
  `APP_NOT_OWNED` for apps not installed by Play; that path is silent too and
  covered by the unit test.)

## Reviewers

- Pending.
