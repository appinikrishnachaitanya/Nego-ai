function canAutoAccept(offer, listing, settings, sellerApproved) {
  return sellerApproved === true &&
    settings?.autoAccept === true &&
    offer.status === "pending" &&
    offer.buyerUid !== offer.sellerUid &&
    listing?.active === true &&
    listing.sellerUid === offer.sellerUid &&
    listing.name === offer.name &&
    Number.isInteger(offer.quantity) && offer.quantity > 0 && offer.quantity <= 99 &&
    Number.isInteger(listing.stock) && listing.stock >= offer.quantity &&
    Number.isInteger(listing.priceCents) && listing.priceCents > 0 &&
    Number.isInteger(offer.unitCents) && offer.unitCents >= listing.priceCents && offer.unitCents <= 10_000_000;
}

module.exports = { canAutoAccept };
