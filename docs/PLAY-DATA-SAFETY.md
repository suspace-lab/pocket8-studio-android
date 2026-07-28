# Google Play Data safety declaration worksheet

Reviewed against the application source on 2026-07-19. This worksheet applies only while the shipped app has no ads, analytics, crash reporter, account system, developer backend, or additional SDKs. Re-run the audit before every release.

Official guidance: <https://support.google.com/googleplay/android-developer/answer/10787469>

## Recommended Play Console answers

### Data collection and security

- Does the app collect or share required user data types? **Yes** — use the conservative declaration below because the app receives Google Play purchase status.
- Is all collected data encrypted in transit? **Yes** — Google Play Billing and GitHub requests use encrypted provider connections; Android cleartext traffic is disabled.
- Can users request deletion? **No developer-held account data exists.** Answer the Console question according to its current wording. Local data is deleted through project/runtime controls, Clear storage, or uninstall. Google Play and GitHub records must be managed with those providers.

### Financial info → Purchase history

- Collected: **Yes**
- Shared: **No**
- Processed ephemerally: **Yes**
- Required or optional: **Optional** — only users who open, purchase, or restore Pixtridge Pro invoke billing.
- Purpose: **App functionality**
- Explanation: Google Play returns purchase state and a purchase token. Pixtridge acknowledges the transaction and determines whether Pro is active. The app does not send the token to a developer server, persist it as developer analytics, or use it for advertising or profiling.

### All other listed data types

- Collected: **No**, provided the release contains no new network, analytics, advertising, account, cloud, or diagnostics feature.
- Shared: **No** under the present implementation.

## GitHub import rationale

GitHub import is an optional, specific user-initiated action. The app sends the public file URL the user supplied to `raw.githubusercontent.com` and downloads the response directly to the device. The app does not upload project content, enumerate an account, authenticate to GitHub, or send the URL to the Pixtridge developer. Google Play's guidance excludes a transfer from “sharing” when it is based on a specific user-initiated action and the user reasonably expects the transfer.

The privacy policy and the import dialog nevertheless disclose GitHub's receipt of the URL, IP address, `Pixtridge` user agent, request time, and connection metadata. If Play Console guidance, the implementation, or GitHub integration changes, reassess whether a data type such as User IDs, Files and docs, App interactions, or Web browsing must be declared.

## Billing rationale

The app never receives the user's card number or other payment instrument. Google Play collects that information directly under Google's terms, so it is not declared by Pixtridge. Purchase state is declared conservatively because it is returned to the app, even though processing is in memory and limited to entitlement delivery.

## Release evidence checklist

- Privacy-policy URL: `https://github.com/suspace-lab/pocket8-studio-android/blob/main/docs/PRIVACY-POLICY.md`
- In-app privacy policy and terms are present under **Privacy & terms**.
- Manifest has `android:usesCleartextTraffic="false"`.
- Only expected network paths remain: Google Play Billing and user-initiated GitHub HTTPS import.
- APK contains no analytics, advertising, crash-reporting, or account SDK.
- Play Console support email must be set by the account owner and must match the store listing.
- Export the submitted Data safety CSV from Play Console and retain it with the release evidence.
