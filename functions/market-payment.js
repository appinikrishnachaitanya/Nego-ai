const { randomUUID } = require("node:crypto");
const { getFirestore } = require("firebase-admin/firestore");
const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret, defineString } = require("firebase-functions/params");

const credentials = defineSecret("MARKET_PAYPAL_CREDENTIALS");
const runtimeAccount = defineString("MARKET_PAYMENTS_SERVICE_ACCOUNT", { default: "" });
const api = "https://api-m.sandbox.paypal.com";
const currency = "USD";

function dollars(cents) {
  return (cents / 100).toFixed(2);
}

function verifiedUnit(order, payment) {
  const unit = order.purchase_units?.[0];
  const item = unit?.items?.[0];
  if (order.id !== payment.orderId || order.purchase_units?.length !== 1 || !unit || unit.custom_id !== payment.offerId ||
      unit.payee?.merchant_id !== payment.merchantId ||
      unit.amount?.currency_code !== currency || unit.amount?.value !== dollars(payment.totalCents) ||
      unit.items?.length !== 1 || !item || item.name !== payment.itemName || item.quantity !== String(payment.quantity) ||
      item.unit_amount?.currency_code !== currency || item.unit_amount?.value !== dollars(payment.unitCents)) {
    throw new HttpsError("failed-precondition", "PayPal terms did not match the confirmed offer.");
  }
  return unit;
}

function completedCaptureId(order, unit, payment) {
  const captures = unit.payments?.captures || [];
  if (order.status !== "COMPLETED" || captures.length !== 1 || captures[0]?.status !== "COMPLETED") return null;
  const capture = captures[0];
  if (!capture.id || capture.amount?.currency_code !== currency ||
      capture.amount?.value !== dollars(payment.totalCents)) {
    throw new HttpsError("failed-precondition", "PayPal’s capture did not match the agreed total.");
  }
  return capture.id;
}

function paypalConfig() {
  let config;
  try {
    config = JSON.parse(credentials.value());
  } catch {
    throw new HttpsError("failed-precondition", "Marketplace PayPal Sandbox checkout is not configured yet.");
  }
  if (typeof config?.clientId !== "string" || !config.clientId ||
      typeof config.clientSecret !== "string" || !config.clientSecret ||
      typeof config.merchantId !== "string" || !/^[2-9A-HJ-NP-Z]{13}$/.test(config.merchantId)) {
    throw new HttpsError("failed-precondition", "Marketplace PayPal Sandbox checkout is not configured yet.");
  }
  return config;
}

async function paypalClient({ clientId, clientSecret }) {
  const basic = Buffer.from(`${clientId}:${clientSecret}`).toString("base64");
  const oauth = await fetch(api + "/v1/oauth2/token", {
    method: "POST", headers: { Authorization: `Basic ${basic}`, "Content-Type": "application/x-www-form-urlencoded" },
    body: "grant_type=client_credentials", signal: AbortSignal.timeout(15_000),
  });
  if (!oauth.ok) throw new HttpsError("unavailable", "PayPal Sandbox is unavailable.");
  const { access_token: token } = await oauth.json();
  return async (path, body, requestId) => {
    const headers = {
      Authorization: `Bearer ${token}`, "Content-Type": "application/json",
      Prefer: "return=representation",
    };
    if (requestId) headers["PayPal-Request-Id"] = requestId;
    const response = await fetch(api + path, {
      method: body === undefined ? "GET" : "POST", headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: AbortSignal.timeout(15_000),
    });
    if (!response.ok) throw new HttpsError("unavailable", "PayPal couldn’t complete this request. Try checking payment again.");
    return response.json();
  };
}

exports.marketPaymentReturn = onRequest({ invoker: "public" }, (_request, response) => {
  response.set("Cache-Control", "no-store");
  response.type("text").send("Return to Nego and select Check payment to verify your PayPal approval.");
});

exports.marketPayment = onCall({
  enforceAppCheck: true, secrets: [credentials], serviceAccount: runtimeAccount, timeoutSeconds: 90,
}, async ({ auth, data }) => {
  if (!auth) throw new HttpsError("unauthenticated", "Sign in to open checkout.");
  if (typeof data?.offerId !== "string" || !/^[a-z0-9]{20}$/i.test(data.offerId) ||
      !["start", "capture"].includes(data.action)) {
    throw new HttpsError("invalid-argument", "Invalid checkout request.");
  }
  if (!runtimeAccount.value()) {
    throw new HttpsError("failed-precondition", "Marketplace PayPal Sandbox checkout is not configured yet.");
  }
  const config = paypalConfig();
  const { offerId, action } = data;
  const db = getFirestore();
  const offerRef = db.collection("marketOffers").doc(offerId);
  const paymentRef = db.collection("marketPayments").doc(offerId);
  const payment = await db.runTransaction(async (tx) => {
    const [offerDoc, paymentDoc] = await tx.getAll(offerRef, paymentRef);
    const offer = offerDoc.data();
    if (!offer || offer.buyerUid !== auth.uid) throw new HttpsError("permission-denied", "This offer belongs to another buyer.");
    if (offer.status !== "accepted") throw new HttpsError("failed-precondition", "The seller must confirm this offer first.");
    const existing = paymentDoc.data();
    if (existing) return existing;
    if (action !== "start") throw new HttpsError("failed-precondition", "Open PayPal before checking payment.");
    const { name: itemName, unitCents, quantity } = offer;
    const totalCents = unitCents * quantity;
    if (typeof itemName !== "string" || !itemName || itemName.length > 80 ||
        !Number.isInteger(quantity) || quantity < 1 || quantity > 99 ||
        !Number.isSafeInteger(unitCents) || unitCents <= 0 || !Number.isSafeInteger(totalCents)) {
      throw new HttpsError("failed-precondition", "The agreed total is invalid.");
    }
    const record = {
      offerId, sellerUid: offer.sellerUid, merchantId: config.merchantId, itemName, unitCents, quantity, totalCents,
      createKey: randomUUID(), captureKey: randomUUID(), startedAtMs: Date.now(),
    };
    tx.create(paymentRef, record);
    return record;
  });
  if (payment.captureId) return { status: "paid" };
  if (payment.merchantId !== config.merchantId) {
    throw new HttpsError("failed-precondition", "This checkout belongs to a different PayPal Sandbox account.");
  }

  const paypal = await paypalClient(config);
  const orders = "/v2/checkout/orders";
  let orderId = payment.orderId;
  if (!orderId) {
    if (action !== "start") throw new HttpsError("failed-precondition", "Open PayPal before checking payment.");
    // Keep retries within PayPal's idempotency window when the first response was lost.
    if (Date.now() - payment.startedAtMs > 60 * 60 * 1000) {
      throw new HttpsError("failed-precondition", "This unfinished checkout needs seller support before it can be retried.");
    }
    const project = process.env.GCLOUD_PROJECT || process.env.GOOGLE_CLOUD_PROJECT;
    if (!project) throw new Error("Firebase project is unavailable");
    const returnUrl = `https://us-central1-${project}.cloudfunctions.net/marketPaymentReturn`;
    const itemTotal = { currency_code: currency, value: dollars(payment.totalCents) };
    const created = await paypal(orders, {
      intent: "CAPTURE",
      purchase_units: [{
        custom_id: offerId, payee: { merchant_id: payment.merchantId },
        amount: { ...itemTotal, breakdown: { item_total: itemTotal } },
        items: [{
          name: payment.itemName, quantity: String(payment.quantity),
          unit_amount: { currency_code: currency, value: dollars(payment.unitCents) },
        }],
      }],
      payment_source: { paypal: { experience_context: {
        shipping_preference: "NO_SHIPPING", user_action: "PAY_NOW", return_url: returnUrl, cancel_url: returnUrl,
      } } },
    }, payment.createKey);
    orderId = created.id;
    if (typeof orderId !== "string" || !/^[A-Z0-9]{1,36}$/.test(orderId)) {
      throw new HttpsError("unavailable", "PayPal didn’t return a valid order.");
    }
    // Persist the provider ID even if the subsequent GET fails, so retries resume this order.
    await paymentRef.update({ orderId });
  }
  payment.orderId = orderId;
  let order = await paypal(`${orders}/${orderId}`);
  let unit = verifiedUnit(order, payment);
  if (action === "capture" && order.status === "APPROVED" && !unit.payments?.captures?.length) {
    await paypal(`${orders}/${orderId}/capture`, {}, payment.captureKey);
    order = await paypal(`${orders}/${orderId}`);
    unit = verifiedUnit(order, payment);
  }
  const captureId = completedCaptureId(order, unit, payment);
  if (captureId) {
    const batch = db.batch();
    batch.update(paymentRef, { captureId });
    batch.update(offerRef, { paymentStatus: "paid" });
    await batch.commit();
    return { status: "paid" };
  }
  if (unit.payments?.captures?.length || order.status === "COMPLETED") return { status: "processing" };
  if (action === "capture") return { status: "pending" };
  if (order.status === "APPROVED") return { status: "ready" };
  if (!["CREATED", "PAYER_ACTION_REQUIRED"].includes(order.status)) {
    throw new HttpsError("failed-precondition", "This PayPal order is no longer available.");
  }
  const link = order.links?.find(link => ["approve", "payer-action"].includes(link.rel));
  const approveUrl = link?.href || `https://www.sandbox.paypal.com/checkoutnow?token=${orderId}`;
  return { status: "approval", approveUrl };
});

exports.verifiedUnit = verifiedUnit;
exports.completedCaptureId = completedCaptureId;
