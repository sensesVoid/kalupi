<p align="center">
  <img src="docs/branding/logo.png" alt="Kalupi" width="180">
</p>

<h1 align="center">Kalupi</h1>

<p align="center">Bawat piso, may trabaho.</p>

Kalupi is a Filipino personal-finance app for Android: an envelope budget on top of a
plain ledger, built offline-first. Your money is yours - no account and no cloud. Core
features work offline. The app uses the internet only when you turn on an optional
feature that needs it: the AI assistant (with your own API key) or market prices.

## What you can do

- **Track every account in one place** - cash, e-wallets, banks and credit cards, with
  balances derived from what actually happened.
- **Capture in a couple of taps** - expenses, income and transfers, with a category,
  account, date and note.
- **Browse your activity** - newest first, grouped by day with daily totals, filterable
  by date, amount, category, account and kind. Edit, delete, and undo a delete.
- **Give every peso a job** - assign money to envelopes, move money between them, and
  cover an overspend from another envelope.
- **Close a period** - unspent spendable money sweeps back to *To assign* for the next one.
- **Know where you stand** - home shows what is safe to spend, what is still to assign,
  upcoming goals, and the envelope that needs attention first.
- **Keep an encrypted backup** - save an encrypted file to a folder you choose and restore
  it with your passphrase. Nothing is uploaded.
- **Optional extras** - an AI assistant that uses your own API key, and market prices
  for reference.

## How it works

Kalupi follows one equation:

```
sum(balance of every account) == sum(envelope available) + readyToAssign
```

`readyToAssign` is always derived, never accumulated, so the numbers cannot drift apart.

## Install

**[Download the latest APK](https://github.com/sensesVoid/kalupi/releases/latest/download/app-release.apk)**
- one tap on your Android phone (allow installs from unknown sources).

Or build the release APK yourself (see "Release signing" below for the signing files):

1. Run `.\gradlew.bat :app:assembleRelease`
2. Install `app/build/outputs/apk/release/app-release.apk` on your Android phone
   (allow installs from unknown sources).

For development, use `.\gradlew.bat :app:assembleDebug` and
`app/build/outputs/apk/debug/app-debug.apk`.

## Build from source

Requires JDK 17 and the Android SDK (platform 35).

```
.\gradlew.bat assembleDebug
.\gradlew.bat test
```

### Release signing

Release builds read the signing values from `keystore.properties` in the project root:

```
storeFile=keystore/kalupi-release.jks
storePassword=<password>
keyAlias=kalupi-release
keyPassword=<password>
```

The keystore and `keystore.properties` are not committed to git. Keep a safe backup of
both. If you lose the keystore, you cannot publish updates for the app. Release builds
are minified with R8 and unused resources are removed.

Built with Kotlin, Jetpack Compose and Room. Money is `Long` centavos end to end.

## Docs

| | |
|---|---|
| `docs/product/SPEC.md` | The authoritative design: financial model, screens, schema |
| `docs/product/OPEN_DECISIONS.md` | The questions the spec answers, and what was rejected |
| `docs/superpowers/plans/` | Implementation plans |
| `docs/engineering/DEPENDENCY_REGISTER.md` | Every dependency and why it is that version |
