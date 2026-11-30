# Nego development workflow

## Firebase App Check and AI testing

- Before testing Firebase AI Logic on any Android debug build, verify App Check registration for each test device by using the Firebase CLI against the Android app and project in `app/google-services.json`.
- If the installed build supplies a new debug token, register that SDK-generated token with `firebase appcheck:debugtokens:create`, including the correct `--app` and `--project` and using `--no-save-local`. Reuse existing registration when the token is unchanged. Verify the build by running an AI action and checking its reported inference source.
- Keep debug tokens out of source files, command transcripts, screenshots, and build artifacts. The CLI prints the token on successful creation, so capture and redact its output. Leave App Check enforcement enabled and keep the debug provider out of release builds.
- Use `InferenceMode.PREFER_ON_DEVICE` for Firebase AI Logic calls and honor cloud consent. Report the SDK's actual source in Routing Inspector. Keep private Live Deal price limits on the device and out of prompts and Firebase.

## Marketplace setup and changes

- Create the Firebase Authentication user first. Approve the seller by writing boolean `enabled: true` to `sellerAccounts/<uid>` with administrator access in the same project. Use the seller's Firebase Auth UID as the document ID. Keep seller credentials in Firebase Auth and out of Remote Config and source.
- Let signed-in buyers browse published inventory. Keep inventory edits and seller settings scoped to the owning seller, and offer access scoped to the buyer and the chosen seller. Verify these boundaries with the Firestore emulator suite documented in [README.md](README.md).
- For a marketplace end-to-end test, use separate seller and buyer identities. Verify seller approval, publishing, buyer seller selection, Manual review, Auto stock reservation, and opt-in push delivery. Auto uses the published price and available stock. Agreement and payment are separate steps.
- For live Firebase work, resolve the project from `app/google-services.json`. Report which rules and functions were deployed and which flows were verified on-device.
