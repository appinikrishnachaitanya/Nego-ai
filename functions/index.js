const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { canAutoAccept } = require("./policy");

initializeApp();
const db = getFirestore();
const payments = require("./market-payment");
exports.marketPayment = payments.marketPayment;
exports.marketPaymentReturn = payments.marketPaymentReturn;

exports.processMarketOffer = onDocumentCreated({ document: "marketOffers/{id}", retry: true }, async (event) => {
  if (!event.data) return;
  const ref = event.data.ref;
  const result = await db.runTransaction(async transaction => {
    const offer = (await transaction.get(ref)).data();
    if (!offer) return null;
    const seller = db.collection("sellerAccounts").doc(offer.sellerUid);
    const settings = db.collection("marketSellerSettings").doc(offer.sellerUid);
    const listing = db.collection("marketListings").doc(offer.listingId);
    const [approvalDoc, settingsDoc, listingDoc] = await transaction.getAll(seller, settings, listing);
    const approved = approvalDoc.get("enabled") === true;
    const prefs = settingsDoc.data();
    const stock = listingDoc.data();
    let confirmed = offer.automated === true && offer.status === "accepted";
    if (canAutoAccept(offer, stock, prefs, approved)) {
      transaction.update(listing, { stock: stock.stock - offer.quantity, lastReservationId: ref.id });
      transaction.update(ref, { status: "accepted", automated: true });
      confirmed = true;
    }
    return approved && prefs?.notifications === true && (confirmed || offer.status === "pending")
      ? { sellerUid: offer.sellerUid, kind: confirmed ? "confirmed" : "review" }
      : null;
  });
  if (!result) return;
  const devices = await db.collection("marketPushTokens").doc(result.sellerUid).collection("devices").get();
  const tokens = [...new Set(devices.docs.map(doc => doc.get("token")).filter(Boolean))];
  for (let offset = 0; offset < tokens.length; offset += 500) {
    const delivery = await getMessaging().sendEachForMulticast({
      data: { ...result, offerId: event.params.id },
      android: { priority: "high", ttl: 3600_000 },
      tokens: tokens.slice(offset, offset + 500),
    });
    if (delivery.responses.some(item => !item.success &&
      !["messaging/registration-token-not-registered", "messaging/invalid-registration-token"].includes(item.error?.code))) {
      throw new Error("A seller push failed and can be retried.");
    }
  }
});
