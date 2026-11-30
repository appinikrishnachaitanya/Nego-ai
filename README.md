# Nego

Nego is an Android shopping and negotiation app built with Kotlin, Jetpack Compose,
and Firebase AI Logic for [#BuildHybridAI](https://firebasehybridaihackathon.devpost.com/).
It uses the [ShopSide backend](https://github.com/appinikrishnachaitanya/ShopSide)
for live Channel3 retailer search and merchant checkout.

## Shop and negotiate

- **Shop** opens on **Shop from Nego sellers**. Search all published, in-stock
  listings by product or store name, then open a specific listing to send an
  offer. **Offers I sent** tracks those marketplace offers. **Retailers** opens
  the separate retailer search.
- **Live deals → Request offers from sellers** shares an item and opening price
  with approved sellers. When a seller responds from the buyer request board,
  the buyer can find the reply and reopen the negotiation in
  **Live deals → My offers**.
- **Private Live Deals** let two people join by invite code. Each person can
  enter a private price limit that stays on their phone. They can exchange
  offers, or use **Deal Match** to find mutually acceptable terms. Agreement
  records the terms in Firestore. Payment is a separate action.
- **Cart and orders** include AI explanations and insights. For merchant
  checkout, open **Cart → Review cart → Request seller offer**, then accept a
  merchant quote and review the signed checkout terms before continuing to
  PayPal Sandbox. For an accepted marketplace offer, the buyer opens
  **Shop → Offers I sent → Review order and pay** to see the agreed terms and start checkout.
  After paying, **View order summary** reopens those terms and the payment status.

## Hybrid AI

Firebase AI Logic uses `InferenceMode.PREFER_ON_DEVICE`. The app asks for consent
before enabling cloud fallback. **Routing Inspector** shows model readiness and
the SDK-reported inference source. Private buyer and seller limits are checked
locally and excluded from prompts and Firestore.

Deal Coach suggests negotiation questions and handoff checks. The seller’s
inventory assistant drafts product listings from typed notes, UTF-8 text, CSV
or JSON files, or on-device speech recognition where supported. Sellers review
drafts before publishing.

## Android setup

1. Register the Android package `com.nego.ai` in Firebase and save the downloaded
   configuration as `app/google-services.json`.
2. Set up Firebase AI Logic, Firestore, Authentication, and App Check for that
   project. Enable Anonymous sign-in for guest access. If using Google Sign-In,
   register the build’s signing certificate SHA-1 on the Android app and
   download the updated configuration.
3. Point `BACKEND_URL` in `app/build.gradle.kts` at the ShopSide API. Merchant
   checkout requires an eligible merchant and a configured PayPal Sandbox
   integration on that backend.
4. Run `./gradlew assembleDebug` or `./gradlew.bat assembleDebug` on Windows and
   install the APK. Before running a Firebase AI action, follow the per-device
   App Check instructions in [AGENTS.md](AGENTS.md).
5. For on-device inference, follow the [hackathon resources](https://firebasehybridaihackathon.devpost.com/resources)
   and [AICore Developer Preview setup](https://developers.google.com/ml-kit/genai/aicore-dev-preview).
   Check readiness in **Routing Inspector**, then run Deal Coach and verify the
   reported source. To verify cloud fallback, repeat on a device without a
   supported local model and grant cloud consent.

## Seller marketplace setup

1. In Firebase Authentication, enable **Email/Password**, then open
   **Users → Add user** and create the seller. Copy the Firebase Auth UID
   after the user exists. [Firebase Auth setup](https://firebase.google.com/docs/auth/android/manage-users)
2. In the same project, use an administrator account to create the Firestore
   document `sellerAccounts/<uid>` with the field `enabled` set to boolean
   `true`. The Android app can read the signed-in seller’s approval.
3. Enable the FCM HTTP v1 API and give the Cloud Function’s runtime service
   account permission to send messages in the project. Deploying the function
   requires the Blaze plan. Use the Firebase project ID from
   `app/google-services.json` and run the commands below.
   [FCM setup](https://firebase.google.com/docs/cloud-messaging/send/admin-sdk) ·
   [Cloud Functions setup](https://firebase.google.com/docs/functions/get-started)

   ```sh
   npm ci --prefix functions
   firebase deploy --only "firestore:rules,functions:processMarketOffer" --project "<project-id>"
   ```

4. On the seller’s phone, sign in under **Seller sign-in**, set the store name
   in **Seller settings**, and opt in to notifications. Grant Android’s
   notification permission if prompted. Open **My products** to add and
   publish inventory.
5. On a second phone with a separate buyer identity, open **Shop from Nego
   sellers**, choose a listing, and send an offer. With **Manual** selected,
   check the seller’s review notification and inbox, then accept from the
   seller’s phone. With **Auto** selected, send a new offer at or above the
   current listing price with enough stock. Check for automatic acceptance,
   the stock reservation, and a confirmation notification. A below-price
   offer stays open for review. If stock drops after an offer is sent, Auto
   leaves it open for review until the seller can act on it.

Use **Sign out** before changing between buyer and seller accounts. To return
to an existing seller session, open the seller workspace from the welcome
screen.

Firestore rules enforce seller approval, listing ownership, and offer access
for the buyer and chosen seller. Auto uses the seller’s published price and
available stock in a Firestore transaction. Generative AI assists with
inventory and negotiation wording.

After redeploying `processMarketOffer`, verify that its runtime identity can
read and write Firestore and send FCM messages. Its Eventarc trigger can use a
separate identity with Eventarc delivery and Cloud Run invocation permissions.

## Marketplace PayPal Sandbox

Marketplace checkout uses one configured PayPal Sandbox business account,
following the same payment pattern as ShopSide. The buyer’s app sends the
offer ID and checkout action. The function loads the accepted terms from
Firestore and charges the agreed amount against the configured Sandbox
merchant account. Individual sellers do not receive payouts from this flow.

Set the Firebase secret `MARKET_PAYPAL_CREDENTIALS` to a JSON object with
`clientId`, `clientSecret`, and `merchantId` from the same PayPal Sandbox
business account. The existing ShopSide Sandbox values can be used if
you have access to them. Use
`firebase functions:secrets:set MARKET_PAYPAL_CREDENTIALS --project <project-id>`
to enter it through the CLI. Set `MARKET_PAYMENTS_SERVICE_ACCOUNT` to the
function runtime account with Firestore and secret access in the
project-specific Functions environment file.

```sh
firebase deploy --only "functions:marketPayment,functions:marketPaymentReturn" --project "<project-id>"
```

From an accepted offer, pay using a separate PayPal Sandbox buyer account.
Return to Nego after approval and select **Check payment**. Both participants
see **Paid** after the backend verifies a completed capture for that offer,
merchant, amount, and currency.

## Local verification

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug --console=plain
npm test --prefix functions
firebase emulators:exec --only auth,firestore --project demo-nego "node tests/live-deals.rules.test.mjs"
```

The emulator suite covers Live Deal access, seller approval, offer visibility,
and stock reservation. Verify notification delivery and AI routing separately
on Android.
