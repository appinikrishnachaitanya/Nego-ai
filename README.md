# Nego

**Nego negotiates. You decide.**

A personal AI agent for #BuildHybridAI 2026 (Firebase's Firebase AI Logic
hybrid-inference hackathon). Built on top of the deployed
[ShopSide](https://github.com/appinikrishnachaitanya/ShopSide) backend —
this repo is the new, Android-only, Kotlin client.

## The idea

Two people are negotiating a purchase. The buyer has a walk-away limit. The
seller has a floor price. Neither number should ever leave either phone —
but both people still want an AI agent working on their behalf.

Nego gives each side a private agent that reasons about their own secret
locally, in plain Kotlin, and only ever asks Firebase AI Logic to explain or
draft text around a decision that has *already been made*. A third agent —
the Mediator — reasons only over what the other two agents made public.

This holds regardless of which lane a given AI call lands on. Every model
in this app is created with `InferenceMode.PREFER_ON_DEVICE`: try Gemini
Nano on this phone first, fall back to cloud Gemini automatically. Privacy
comes from *what we put in the prompt*, not from which lane handles it.

## The agents

| Agent | Role | Ever sees a private number? |
| --- | --- | --- |
| **Buyer Agent** | Accept / counter / walk away — decided in Kotlin against the buyer's limit | No — only the public offer price |
| **Seller Agent** | Computes a counter-price in Kotlin against the floor, drafts the message | No — only the counter price it's about to publish |
| **Mediator Agent** | A third, independent voice — synthesizes the buyer's and seller's *public* positions only | No — never sees either secret |
| **Negotiation Writer** | Drafts a persuasive deal-rescue ask to a merchant | No |
| **Room Digest** | Summarizes shared chat/saved items for two people shopping together | No secrets involved either way |
| **Receipt Co-Pilot** | A celebratory one-liner once a purchase is captured | No |
| **Product Discovery** | ReAct-pattern: AI parses a search query into a constrained filter, plain Kotlin applies it against the local catalog, AI narrates the results | No |
| **Comparison Agent** | Summarizes the tradeoffs across the products you've picked to compare | No |
| **Price-Tag Reading** | Multimodal — reads a photographed price tag and extracts the product/price | No |
| **Order Insights** | One warm sentence about your negotiating track record, from your own order history | No — only aggregate counts/totals, never per-order detail |

Every call goes through one front door — `HybridAgent.run()` — so "all AI
inference goes through Firebase AI Logic" is true by construction, and every
call is logged to the **Routing Inspector** with the real lane it ran on
(read from `GenerateContentResponse.inferenceSource`, not guessed) and which
fields were withheld from its prompt.

## Two frontier bets — where the market is still building

Market research for this submission, not guesses:

1. **Device-signed payment mandates.** Google's Agent Payments Protocol
   (AP2) was donated to the FIDO Alliance in April 2026 and is still at
   v0.2 — agent identity and mandate revocation are explicitly open
   problems industry-wide. Nego implements a small, honest slice of the
   same idea with Android Keystore: the Buyer Agent's accepted offer is
   signed by a non-exportable, on-device key *before* checkout, and the
   signature is verified locally. The LLM drafts explanations; it never
   signs a payment — only this device's hardware-backed key can.
   See `trust/PaymentMandate.kt`.
2. **On-device negotiation personalization.** Stanford HAI's 2026 work on
   portable personal memory and the broader AI-memory-market literature
   converge on the same unsolved problem: personalization that survives
   across sessions without becoming a privacy liability. `NegotiationMemory`
   stores only the *ratio* of past accepted offers to the buyer's limit, in
   plain SharedPreferences, never synced anywhere — and even that ratio
   never reaches an AI prompt directly, only a human-written sentence
   derived from it does. The Buyer Agent genuinely gets more personal the
   more you use it, on this device alone.

## Positioning: Nego vs. the personal agents that already exist

Meta's **Muse** launched September 8, 2026 with almost our exact pitch —
"negotiates on your behalf and pays with your card." That's useful: it
proves the category is real and gives a judge a familiar reference point.
Here is where it, and the others, still fall short — and what Nego does
differently in each case:

| Gap in today's personal agents | Evidence | What Nego does instead |
| --- | --- | --- |
| **To negotiate for you, they have to know your secrets.** Muse runs in a cloud VM; its promised user-held-key "Confidential VM" hadn't shipped as of this writing. | Meta's own launch materials; coverage notes the privacy claims are unaudited | The walk-away limit is compared in plain Kotlin on the phone and never enters a prompt, a network call, or Firestore. Structural, not promised. |
| **Consent is per-action pop-ups — or missing entirely.** NPR (Nov 25, 2026) reported agents sending a user's home address to a Marketplace buyer and booking a hotel without consent; a leaked Gemini Spark screen warned it "may... make purchases without asking." | NPR; MarkTechPost/Gemini Spark coverage | **Bounded autonomy.** You sign one open mandate on-device; Autopilot haggles freely inside it and *cryptographically cannot* settle above it — the closed mandate must verify inside the open one. |
| **Merchants block them.** Amazon blocks Muse, saying its agents didn't identify themselves while browsing. | Public reporting on Amazon vs. Muse | Two-sided by design: the seller runs its own agent, and every deal carries a device-signed mandate a merchant can verify. Merchants are a party to the negotiation, not a site being scraped. |
| **One-sided.** Muse, OpenAI's Dots and Gemini Spark serve only the buyer. | Product descriptions | Buyer Agent, Seller Agent, and a neutral Mediator that sees only public positions. |

**The one-line frame:** *Muse negotiates for you by knowing everything about
you. Nego negotiates for you without knowing your limit.*

## Why this is a company, not just a demo

**The comp that matters:** PayPal paid **~$4B for Honey** in 2019 — a
browser extension whose entire product was "find you a better price before
you check out." That's the precedent for how much the industry values
anything sitting at the moment just before payment. Nego sits at the same
moment, one layer deeper: Honey *finds* a discount, Nego *negotiates and
closes* one, with a cryptographically signed, auditable trail of who
authorized what.

**Where the open market gap actually is.** "Personal AI shopping assistant"
is crowded and well-funded (Rufus, Klarna's assistant, Persona, Pally,
Martin AI). "Shared cart with friends" is crowded and shallow (ShopKitty,
Friendzy, CoCarting, Crewcart, Shop Together — confirmed by direct research,
none of them has a negotiation layer). The gap nobody has filled yet:
**a trust/verification layer for agentic payments that a normal person can
actually see working.** AP2 is a protocol spec with no visible consumer
product behind it yet. Nego's Routing Inspector and Signed Mandate card are,
right now, one of the only places a cryptographic payment mandate is
*shown*, not just specified. Protocols get adopted by whoever makes them
legible first — Stripe over raw payment-gateway APIs, Plaid over raw bank
APIs. This is a bet on being that layer for agentic commerce.

**Three concrete paths forward, ranked by how fast they could actually move:**

1. **PayPal.** Reported to be piloting as a credential provider for AP2
   right now. A working non-PayPal Android app that signs real mandates and
   settles against PayPal Sandbox is a live reference implementation of
   exactly what their agentic-commerce team is trying to prove out
   industry-wide — the natural next step is getting this in front of that
   team directly, not waiting for them to find it.
2. **Google / Firebase.** They donated AP2 to FIDO and run this hackathon.
   A hybrid-inference, multi-agent, mandate-signing app is the kind of
   project Firebase DevRel showcases — visibility here is the fastest path
   to every other conversation.
3. **The shared-cart apps themselves.** None of ShopKitty, Friendzy,
   CoCarting, Crewcart, or Shop Together has a negotiation engine. Rather
   than compete with five funded-but-shallow products, the Buyer
   Agent / Seller Agent / Mediator pattern in `ai/NegoAgents.kt` is
   architected as a reusable pattern precisely so it could become *their*
   negotiation layer — sell the shovel, not another gold pan.

**What actually needs to happen next, in order:** get this specific repo in
front of (1) and (2) before chasing (3) — a reference implementation with
no audience behind it is just a demo; the fastest way to make it more than
that is visibility with the two organizations who already have budget and
an organizational reason to care about exactly this problem.

## Firebase, used properly (not just AI Logic)

- **Firebase AI Logic** (`com.google.firebase:firebase-ai` +
  `firebase-ai-ondevice`) — hybrid on-device/cloud inference for every agent
  above. See `ai/HybridAgent.kt`, `ai/NegoAgents.kt`, `ai/OnDeviceReadiness.kt`.
- **Firebase App Check** — required by the hackathon rules; debug provider
  for judges, Play Integrity for release (`NegoApplication.kt`).
- **Firebase Auth** (anonymous, with optional Google Sign-In upgrade) —
  identity for Firestore security rules without forcing a judge to create
  an account (`data/NegoAuth.kt`). Signing in with Google requires the
  debug keystore's SHA-1 to be registered against the Android app in
  Firebase — see Setup step 7, this is the single most common cause of a
  Google Sign-In that silently does nothing.
- **Cloud Firestore** — the shared negotiation room at
  `negotiations/{roomId}`. Two phones pointed at the same room see each
  agent's *public* output sync live — this is the real multi-device story,
  not just local state (`data/NegotiationRepository.kt`). Only public
  fields are ever written here; the same rule that keeps secrets out of AI
  prompts keeps them out of Firestore. Purchase history lives in a
  top-level `orders/{orderId}` collection, scoped to `buyerUid` by a
  security rule in `firestore.rules` — deployed with
  `firebase deploy --only firestore:rules` (this project's Firestore
  database is shared with the sibling VaultShield app, so this rule was
  added alongside its existing rules, not instead of them).
- Existing deployed backend (FastAPI, `services/api` in the ShopSide repo)
  is reused as-is for room creation, the merchant offer, and the real
  PayPal Sandbox checkout/capture — see `data/BackendApi.kt`.

## Verified against the real SDK, not guessed

The exact Firebase AI Logic Android API (package names, `InferenceMode`,
`OnDeviceConfig`, `GenerativeModel.onDeviceExtension`,
`GenerateContentResponse.inferenceSource`, dependency versions) was pulled
from Firebase's own Kotlin reference docs and confirmed by a real, green
`./gradlew :app:assembleDebug` in this environment — not written from memory.
One dependency pin exists *because* a build failure surfaced it: see the
comment on the Kotlin plugin version in `build.gradle.kts`.

## Setup

1. Create a Firebase project (console.firebase.google.com) and add an
   Android app with package name `com.nego.ai`.
2. Download its `google-services.json` and place it at
   `app/google-services.json` (copy the structure in
   `app/google-services.json.example` if you want to see the shape first —
   but use the real downloaded file, not a hand-edited copy).
3. In the Firebase console: enable **Firestore** (test mode is fine for the
   demo), enable **Anonymous** sign-in under Authentication, and register an
   **App Check debug token** (the app logs it to Logcat on first run —
   `DebugAppCheckProvider: Enter this debug secret...`).
4. Point `BACKEND_URL` in `app/build.gradle.kts` at the deployed ShopSide
   backend.
5. One line still needed on that backend: `POST /payments/{id}/create`
   should also return `approve_url` (the `rel: "approve"` link PayPal's own
   order-creation response already contains) — see the comment in
   `data/model/Models.kt`. Everything else about the payment flow is reused
   as-is.
6. `./gradlew assembleDebug`, or open in Android Studio and run on a real
   device. On-device Gemini Nano requires a device with AICore (Pixel 9+,
   Galaxy S25+, ...); everywhere else, every call still works — it just
   always lands in the cloud lane, visibly, in the Routing Inspector.
7. If you want Google Sign-In to work (not just anonymous/guest), register
   this build's signing certificate's SHA-1 against the Firebase Android
   app, then re-download `google-services.json` so it picks up the new
   OAuth Android client:
   ```
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
   firebase apps:android:sha:create <androidAppId> <SHA1-no-colons> --project <projectId>
   ```
   Without this step, tapping "Sign in with Google" reaches the real
   account picker and looks like it's working, but Play Services silently
   cancels the flow after an account is picked (`resultCode=0`,
   `RESULT_CANCELED`) with no error shown — easy to mistake for a dead
   button. This bit us during this session's testing; it's not an
   emulator-only quirk, every signing certificate (debug or release) needs
   its own SHA-1 registered.

## What's demo-ready vs. scaffolded

**Real and verified:** the whole `ai/` package, the Routing Inspector, the
negotiation screen, Firestore sync, Auth, the Gradle build (confirmed green
end-to-end in this environment).

**Needs the real `google-services.json` + the one backend tweak above to go
fully live:** the checkout → PayPal approval → capture → receipt path. The
code is real against the existing backend's actual endpoints; it hasn't been
exercised against a live Firebase project or live PayPal Sandbox order from
this environment.
