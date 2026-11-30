const test = require("node:test");
const assert = require("node:assert/strict");
const { canAutoAccept } = require("./policy");

const offer = { status: "pending", sellerUid: "seller", buyerUid: "buyer", name: "Keyboard", quantity: 2, unitCents: 1200 };
const listing = { active: true, sellerUid: "seller", name: "Keyboard", stock: 2, priceCents: 1200 };
const auto = { autoAccept: true };

test("an approved Auto seller can confirm an offer at or above the listed price", () => {
  assert.equal(canAutoAccept(offer, listing, auto, true), true);
  assert.equal(canAutoAccept({ ...offer, unitCents: 1500 }, listing, auto, true), true);
});

test("low prices, unavailable inventory and changed listings need manual review", () => {
  assert.equal(canAutoAccept({ ...offer, unitCents: 1199 }, listing, auto, true), false);
  assert.equal(canAutoAccept(offer, { ...listing, stock: 1 }, auto, true), false);
  assert.equal(canAutoAccept(offer, { ...listing, active: false }, auto, true), false);
  assert.equal(canAutoAccept(offer, { ...listing, name: "Different item" }, auto, true), false);
});

test("manual mode, revoked access, self-offers and prior decisions never auto-confirm", () => {
  assert.equal(canAutoAccept(offer, listing, { autoAccept: false }, true), false);
  assert.equal(canAutoAccept(offer, listing, auto, false), false);
  assert.equal(canAutoAccept({ ...offer, buyerUid: "seller" }, listing, auto, true), false);
  assert.equal(canAutoAccept({ ...offer, status: "accepted" }, listing, auto, true), false);
});
