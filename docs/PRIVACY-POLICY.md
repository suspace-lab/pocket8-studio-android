# Pixtridge privacy policy

Effective date: 2026-07-19

Pixtridge is a local-first Android editor published by the developer identified in its Google Play listing. This policy explains the current `com.pixtridge.studio` application. Pixtridge does not contain advertising, analytics, crash-reporting, user accounts, or a developer-operated telemetry or cloud service.

## Data stored on the device

Projects, recovery snapshots, imported cartridges, runtime state, cartridge save data, and settings are stored in the app's private storage. Pixtridge processes this data on the device to provide editing, playback, recovery, import, and export features. The developer does not receive it.

Users explicitly choose documents when importing or exporting through Android's system document picker. Pixtridge does not scan general device storage. Exported files are written only to the destination selected by the user.

Project backups may be handled by Android Backup according to the user's device and Google account settings. Runtime state and cartridge save-data directories are excluded from cloud backup. Users can disable Android Backup in their device settings.

## Optional GitHub import

When a user chooses **Import GitHub** and supplies a public GitHub file URL, Pixtridge converts that URL to an HTTPS request to `raw.githubusercontent.com` and downloads the selected `.p8` or PNG file directly to the device. The request is initiated only by the user and is limited to GitHub HTTPS hosts and a maximum response size of 4 MB.

GitHub may receive and process the requested URL, IP address, request time, user agent (`Pixtridge`), and ordinary connection metadata under the [GitHub General Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement). This information is sent directly to GitHub, not to a Pixtridge-operated server. Users can avoid this transfer by importing a local document instead.

## Optional Google Play purchase

Pixtridge uses Google Play Billing for the optional one-time `pixtridge_pro` purchase. Google Play processes payment, account, device, fraud-prevention, and transaction information under the [Google Privacy Policy](https://policies.google.com/privacy) and the applicable Google Play terms.

Pixtridge receives purchase status and a purchase token from Google Play only as needed to acknowledge the transaction and determine whether Pro is active. This information is processed in memory; Pixtridge does not send it to a developer-operated server or use it for advertising, analytics, or profiling. Google Play retains and restores the transaction according to its own policies.

## Retention and deletion

Deleting a project removes its working copy but retains a bounded local recovery snapshot so an accidental deletion can be reversed. Runtime save data can be cleared separately in the app. Clearing Pixtridge's storage or uninstalling it removes local data, subject to Android/Google backup restoration behavior.

Pixtridge has no developer account or server-side user profile to delete. Google Play purchase records and GitHub service records are controlled by those providers and must be managed through their respective account, privacy, and support tools.

## Security

Network features use HTTPS, and cleartext traffic is disabled. Imported cartridge code executes in an interpreter sandbox without Android API, network, arbitrary filesystem, package-loading, or cross-project save access. No security measure is absolute; users should import cartridges only from sources they trust.

## Children

Pixtridge is a general-purpose programming tool and is not directed to children. The developer does not knowingly collect children's personal data through a Pixtridge-operated service because no such service exists. Distribution settings must not designate children as a target audience unless the app is separately reviewed for the applicable Google Play Families and local-law requirements.

## Changes and contact

Material changes to data handling will be reflected in this policy, in the in-app copy, and in the Google Play Data safety declaration before the changed version is released.

Privacy and support requests can be submitted through the [Pixtridge support page](https://github.com/suspace-lab/pocket8-studio-android/issues). The public policy URL for Google Play is:

<https://github.com/suspace-lab/pocket8-studio-android/blob/main/docs/PRIVACY-POLICY.md>
