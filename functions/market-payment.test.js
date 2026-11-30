const assert = require("node:assert/strict");
const test = require("node:test");
const { verifiedUnit, completedCaptureId } = require("./market-payment");

const payment = {
  orderId: "PAYPALORDER", offerId: "OFFER", merchantId: "SELLER", totalCents: 1200,
  itemName: "Cable", unitCents: 600, quantity: 2,
};

function providerOrder() {
  return {
    id: payment.orderId,
    status: "APPROVED",
    purchase_units: [{
      custom_id: payment.offerId,
      payee: { merchant_id: payment.merchantId },
      amount: { currency_code: "USD", value: "12.00" },
      items: [{ name: "Cable", quantity: "2", unit_amount: { currency_code: "USD", value: "6.00" } }],
    }],
  };
}

test("only the checkout order for the agreed offer, payee, and total can be captured", () => {
  const order = providerOrder();
  assert.equal(verifiedUnit(order, payment), order.purchase_units[0]);
  for (const change of [
    order => { order.id = "OTHERORDER"; },
    order => { order.purchase_units[0].custom_id = "OTHEROFFER"; },
    order => { order.purchase_units[0].payee.merchant_id = "OTHERSELLER"; },
    order => { order.purchase_units[0].amount.currency_code = "EUR"; },
    order => { order.purchase_units[0].amount.value = "12.01"; },
    order => { order.purchase_units[0].items[0].quantity = "1"; },
    order => { order.purchase_units.push(order.purchase_units[0]); },
  ]) {
    const mismatched = providerOrder();
    change(mismatched);
    assert.throws(() => verifiedUnit(mismatched, payment), /did not match/);
  }
});

test("approval and pending capture are unpaid until the exact capture is completed", () => {
  const order = providerOrder();
  const unit = verifiedUnit(order, payment);
  assert.equal(completedCaptureId(order, unit, payment), null);
  order.status = "COMPLETED";
  const capture = { status: "PENDING", id: "CAPTURE", amount: { ...unit.amount } };
  unit.payments = { captures: [capture] };
  assert.equal(completedCaptureId(order, unit, payment), null);
  capture.status = "COMPLETED";
  assert.equal(completedCaptureId(order, unit, payment), "CAPTURE");
  capture.amount.value = "11.99";
  assert.throws(() => completedCaptureId(order, unit, payment), /did not match/);
});
