# Kalupi

A Filipino personal-finance Android app: an envelope budget on top of a plain
ledger, built offline-first. Phase 1 is dogfooding by one person.

- **Kotlin · Jetpack Compose · Room**, money as `Long` centavos end to end.
- The whole model rests on one equation:
  `Σ balance(every account) == Σ available + readyToAssign`.
- No `INTERNET` permission in Phase 1.

## Build

Requires JDK 17 and the Android SDK (platform 35).

```
.\gradlew.bat assembleDebug
.\gradlew.bat test
```

## Docs

| | |
|---|---|
| `docs/product/SPEC.md` | The authoritative design: financial model, screens, schema |
| `docs/product/OPEN_DECISIONS.md` | The questions the spec answers, and what was rejected |
| `docs/superpowers/plans/` | Implementation plans |
| `docs/engineering/DEPENDENCY_REGISTER.md` | Every dependency and why it is that version |
