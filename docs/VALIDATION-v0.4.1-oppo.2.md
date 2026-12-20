# v0.4.1-oppo.2 validation

Status: final round-display QR APK built and installed; publication awaits its on-watch layout check.

## Implemented behavior

- WebSocket opening has a 20-second deadline; overall connection attempts have a 45-second deadline. API calls have an 18-second total call deadline. Failed attempts close session resources.
- One connection keeper uses bounded retry backoff and responds to default-network changes. Configuration reload retains the connection mutex. Stale token refresh/revocation cannot overwrite newer pairing state.
- Phone transfer distinguishes delivery, watch review and persisted-save acknowledgement. Cancellation, timeout and sending-phone disconnection have explicit states. Unrelated companion GATT disconnections do not cancel the sender.
- Profile save reloads configuration without killing the app. Language uses a revision check and activity recreation.
- HTTP CONNECT, TLS-to-proxy HTTPS and SOCKS5 configuration accept optional credentials. Invalid profiles preserve the prior valid configuration.
- 128 paired English/Simplified Chinese resource keys cover app-owned interface strings. System language and explicit language selection are supported. Model replies, external pages and OS keyboards use their own language settings.
- Internal version 0.4.1-oppo.2 / 6 retains package com.luxwatch.gadget.socks and the existing signing key.

## Completed hardware checks (2026-12-20)

Device: OPPO Watch X3 OWW261, API 30, ARMv7.

- Same-signed in-place upgrade succeeded and retained pairing/profile fields. Chinese labels rendered on the watch. Explicit Chinese and the HTTP/7890 profile persisted across reopening the form.
- Repeated WebSocket upgrade failures returned HTTP 502 and triggered bounded retries. A session recovered to Ready at 16:19:20.
- A fresh app process reached Ready at 16:23:04 with only a connected MOBILE[LTE] network (default network 127). No companion-proxy or VPN network was listed. The watch retained its HTTP profile, establishing an independent connection rather than an old shared-phone session.
- The Bluetooth-disable shell command did not actually disable the adapter. Network conclusions use the observed connected-network inventory, not that command's exit status.
- The user confirmed Android Chrome manual SOCKS5 transfer, watch saving and the phone's persisted-save acknowledgement. Watch logs recorded Ready at 16:26:19 after saving and Ready at 16:26:50 in a new process.
- The user confirmed the phone camera scanner imported the supplied dummy proxy QR into the expected host, port and example fields. The dummy profile was for import-only testing.
- Four horizontal swipes produced 162 frames: median 14 ms, p90 28 ms, p95 32 ms and 40.74% janky frames. This is a short sample, not a controlled comparison or battery assessment.

## Automated and desktop-browser checks

- All 78 gadget tests passed. Windows generated-document comparison uses the generator's newline normalization.
- All 9 selected Android tests passed, including configuration, storage-race, Bluetooth lifecycle and round-display QR bounds. Final optimized APK build succeeded and installed in place.
- All 10 phone JavaScript tests passed, covering validation, URI import, UTF-8 limits, delivery versus saving, rejection, cancellation, timeout and disconnection.
- Desktop browser import, English/Chinese switching and invalid-protocol/port validation passed without console errors.
- English and Chinese resource sets have 128 matching keys, and source resource references resolve.
- APK signing certificate matches the previous release: SHA-256 021d4a4e5e24538b8c1f0cac01906c2c6bcd6c471cb8e4d7e26c40af8db9b811.

## Remaining limitations

- The final round-screen setup QR layout needs installation and visual checking. It uses a centered square at 46% of screen diameter, with separate title and dismiss button placement.
- No live TLS-to-proxy HTTPS success is claimed: the supplied HTTP endpoint rejected proxy-side TLS in previous testing. HTTP CONNECT can carry HTTPS website traffic.
- Long-running stability, battery use, broader device compatibility and other phone/browser combinations were not assessed. Short reconnect and transfer checks do not establish those properties.

The phone page is https://lovingfrank.github.io/lux-watch/proxy/ . The preview branch hosts the page during acceptance; native changes and a new Release are not published before the final layout check.

## Final QR-candidate checkpoint

The final optimized APK built successfully and installed at approximately 16:41.
All 9 selected Android regression tests passed, including the circular-display QR
bounds test. The user confirmed camera import of the dummy proxy QR.

After this install, the new app process again received repeated HTTP 502 WebSocket
upgrade failures (through the 16:43 check) while LTE was the only listed connected
network. Earlier Ready recoveries remain valid observations, but do not establish
that intermittent connection failures are resolved. Publication is held pending the
round-display visual check and further connection diagnosis.

Final APK SHA-256: cb9af2af319084159e0fa1559849524e360feef6cb8b700eeddc2d7479e30719.
