# Amazfit Nav (English, India)

English version of [just-era/amazfit-balance2-nav](https://github.com/just-era/amazfit-balance2-nav), a free turn-by-turn navigation app for Amazfit watches. The original Indonesian README is in [README.id.md](README.id.md).

It plans its own routes with OpenStreetMap. It does not mirror live Google Maps directions and has no live traffic. You can share a place from Google Maps to set the destination.

## What changed from the original
- Phone app, voice guidance, turn instructions and watch app are in English.
- Motorbike routes no longer avoid every toll road, because two-wheelers can use most Indian national highways. They still avoid expressways.
- Fallback place search looks in India first, and the map opens on India until GPS is ready.

## Install (Bip 6)
1. **Phone:** install [amazfit-balance2-nav.apk](../../raw/builds/dist/amazfit-balance2-nav.apk) and allow location and notifications.
2. **Watch:** in Zepp, go to Profile > Settings > About and tap the Zepp logo 7 times. Then go to Profile > your watch > Developer Mode > Scan, and scan the [Bip 6 QR code](../../raw/watch-builds/dist/qr-bip-6.png) from another screen.
3. Turn off battery optimisation for Zepp and Amazfit Nav.

Other watches: see the [watch-builds branch](../../tree/watch-builds/dist).

## Build
GitHub Actions builds both parts on every push to `main`. In a new fork, open the Actions tab and enable workflows first.

MIT licence, original work by just-era.
