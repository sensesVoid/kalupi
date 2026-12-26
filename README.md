<p align="center">
  <img src="docs/branding/logo.png" alt="Kalupi" width="180">
</p>

<h1 align="center">Kalupi</h1>

<p align="center">Bawat piso, may trabaho.</p>

Kalupi is a Filipino personal-finance app for Android: an envelope budget on top of a
plain ledger, built offline-first. Your money is yours - no account, no cloud, no
`INTERNET` permission.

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

## How it works

Kalupi follows one equation:

```
sum(balance of every account) == sum(envelope available) + readyToAssign
```

`readyToAssign` is always derived, never accumulated, so the numbers cannot drift apart.

## Install

Phase 1 is a private dogfood build, installed from the debug APK:

1. Build it: `.\gradlew.bat :app:assembleDebug`
2. Install `app/build/outputs/apk/debug/app-debug.apk` on your Android phone
   (allow installs from unknown sources).

## Build from source

Requires JDK 17 and the Android SDK (platform 35).

```
.\gradlew.bat assembleDebug
.\gradlew.bat test
```

Built with Kotlin, Jetpack Compose and Room. Money is `Long` centavos end to end.

## Docs

| | |
|---|---|
| `docs/product/SPEC.md` | The authoritative design: financial model, screens, schema |
| `docs/product/OPEN_DECISIONS.md` | The questions the spec answers, and what was rejected |
| `docs/superpowers/plans/` | Implementation plans |
| `docs/engineering/DEPENDENCY_REGISTER.md` | Every dependency and why it is that version |
