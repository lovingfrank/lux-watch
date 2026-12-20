# Fork changes and validation

## v0.4.1-oppo.2 candidate

The previous release notes below describe v0.4.1-oppo.1. The candidate adds bounded connection attempts, retry backoff, network recovery, acknowledged phone configuration and 128 paired English/Chinese resources. Internal version: 0.4.1-oppo.2 / 6; existing package and signing key retained.

Phone page: https://lovingfrank.github.io/lux-watch/proxy/ . Android Chrome manual SOCKS5 transfer, watch save, phone saved acknowledgement and reconnection after saving/process restart were accepted. A fresh HTTP-profile connection reached Ready with LTE as the only connected network. The supplied HTTP endpoint rejects TLS-to-proxy, so no successful live HTTPS-proxy acceptance is claimed. The round-screen QR layout fix is being checked. See [validation](VALIDATION-v0.4.1-oppo.2.md) for current results and remaining limits. Historical v0.4.1-oppo.1 details below are retained for context.


## Origin and maintenance

Original project and maintainer: [arvindavidson/lux-watch](https://github.com/arvindavidson/lux-watch).
Fork maintainer: [lovingfrank](https://github.com/lovingfrank).
Baseline: upstream v0.4.1, commit `054650ff96841048cbfc4c9f61df93014f16d222`.
The original project supplies the Muse integration, watch interface, avatar support,
pairing, voice functions and optimized build configuration. This fork retains that work
and adds the configuration and localization changes documented here.

## Changes

A new Settings entry opens an on-watch form for language and proxy selection.
Languages are System, English and Simplified Chinese. Twenty-nine interface entries
have Chinese resources. Several connection messages and other labels still use
upstream English or bilingual strings.

Proxy profiles support direct connection, HTTP CONNECT, HTTPS with TLS to the proxy
server, and SOCKS5. HTTP CONNECT can carry connections to HTTPS destinations.
The HTTPS proxy mode additionally requires the proxy endpoint itself to speak TLS
and present a valid certificate for its host. Select the mode specified by your provider.

The profile form stores an optional username/password in the application's private
no-backup directory. Existing `socks.json` profiles without a type retain SOCKS5 behavior.
Saving applies the new profile on application restart. Credentials are excluded from
published source and binaries. App-private profile storage currently uses a JSON file.
Treat exported profiles and QR codes as secrets.

[Phone setup](proxy/index.html) supports manual fields, proxy-URL import and QR scanning.
Use Chrome on Android over HTTPS for Web Bluetooth. Camera scanning depends on
BarcodeDetector support and camera permission. On the watch open Language / Proxy,
then Receive from phone. Pick the watch from the phone page, send, review and save
on the watch. No public hosted setup-page URL is claimed by this release.
The page must be served over HTTPS by the maintainer or a trusted host.

## Hardware testing

Device: mainland-China OPPO Watch X3, model OWW261, Android API 30, ARMv7.
The package `com.luxwatch.gadget.socks` updates the prior test fork and keeps its
existing pairing and profile data when signed with the same development key.

Observed tests on 20 December 2026:
- Optimized APK compiled and installed, application launched, existing pairing retained.
- Language choices displayed; Simplified Chinese setting persisted and Chinese settings
  labels appeared on-device.
- HTTP CONNECT on the provided HTTP port reached the Muse HTTPS endpoint.
- SOCKS5 with credentials reached that endpoint on the provided SOCKS port.
- A HEAD request to the API root returned HTTP 404, which validates the proxy and TLS
  path. That response alone does not validate a conversation.
- After saving HTTP settings through the on-watch form, the Muse connection reached Ready.
- The supplied HTTP endpoint rejected TLS-to-proxy handshake attempts. This release
  does not claim a successful HTTPS-proxy test against a TLS-capable provider.
- Both HTTP and SOCKS attempts to the supplied mixed port timed out.

Four matching ADB horizontal swipes, sampled with Android gfxinfo:
| Metric | Previous debug APK | Optimized APK |
| --- | --- | --- |
| Rendered frames | 68 | 156 |
| Janky frames | 45 (66.18%) | 73 (46.79%) |
| Median frame time | 93 ms | 14 ms |
| 90th-percentile frame time | 250 ms | 42 ms |

This short device sample is sensitive to avatar activity, network state, temperature,
and page content. It shows a measured improvement with remaining jank.
It does not establish battery-life results or universal performance.

The gadget test run passed 70 of 72 tests. AvatarContractTest.fastAndAllocationFree
exceeded a host timing threshold, and AvatarRequestTest.requestIsUpToDate reported
a generated-document line-ending difference. The optimized APK build subsequently passed.
Phone camera scanning and full phone browser provisioning have not been acceptance-tested.
Voice round trips were not newly validated as part of this release.

## Building and installing

Use Java 17, Android SDK 34, Build Tools 34.0.0 and the checked-in Gradle wrapper.

```sh
./gradlew :app:assembleOptimized
adb install -r app/build/outputs/apk/optimized/app-optimized.apk
```

The optimized variant uses R8/resource shrinking and the upstream development signing
configuration. Keep your signing key private and reuse it for updates. The release APK
is development-signed. Its internal version metadata remains the upstream 0.4.1 / 5.
The fork release tag distinguishes this source revision. The APK is the already-tested
compilation output; documentation and modification notices were added afterwards.

A different signing key prevents updating an existing installation in place.
Uninstalling normally erases pairing and profile data.

## Attribution and reporting

Keep LICENSE and NOTICE with redistributed source and binaries, and identify your own
modifications. Report fork-specific issues in this fork with device model, build,
selected proxy type and a redacted error. Exclude SDK tokens, proxy passwords and
private chats. Credit the original author when sharing screenshots or releases.
