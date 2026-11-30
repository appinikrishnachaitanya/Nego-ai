import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';

const firestoreHost = process.env.FIRESTORE_EMULATOR_HOST;
const authHost = process.env.FIREBASE_AUTH_EMULATOR_HOST;
const project = 'demo-nego';
const localHost = /^(localhost|127\.0\.0\.1):[0-9]+$/;
assert.match(firestoreHost ?? '', localHost);
assert.match(authHost ?? '', localHost);

const database = `projects/${project}/databases/(default)`;
const firestore = `http://${firestoreHost}/v1/${database}/documents`;
let room = `liveDeals/${randomUUID().replaceAll('-', '')}`;
let name = `${database}/documents/${room}`;

async function guest(credentials = {}) {
    const response = await fetch(
        `http://${authHost}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo`,
        {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ ...credentials, returnSecureToken: true }),
        },
    );
    if (!response.ok) {
        const failure = await response.json();
        assert.fail(`Create a test guest: ${failure.error?.message ?? response.status}`);
    }
    return response.json();
}

function encodeValue(value) {
    if (typeof value === 'number') return { integerValue: String(value) };
    if (typeof value === 'boolean') return { booleanValue: value };
    if (Array.isArray(value)) return { arrayValue: { values: value.map(encodeValue) } };
    if (typeof value === 'object') return { mapValue: { fields: encode(value) } };
    return { stringValue: value };
}

function encode(fields) {
    return Object.fromEntries(Object.entries(fields).map(([key, value]) => [key, encodeValue(value)]));
}

async function call(url, user, expected, label, options = {}) {
    const response = await fetch(url, {
        ...options,
        headers: {
            'Content-Type': 'application/json',
            ...(user ? { Authorization: `Bearer ${user.idToken}` } : {}),
        },
    });
    assert.equal(response.status, expected, label);
    console.log(label);
    return response;
}

function update(user, patch, expected, label) {
    return call(`${firestore}:commit`, user, expected, label, {
        method: 'POST',
        body: JSON.stringify({
            writes: [{ update: { name, fields: encode(patch) }, updateMask: { fieldPaths: Object.keys(patch) } }],
        }),
    });
}

const [buyer, seller, outsider] = await Promise.all([guest(), guest(), guest()]);
function createDeal() {
    return call(`${firestore}:commit`, buyer, 200, 'Buyer creates an invite-only deal', {
    method: 'POST',
    body: JSON.stringify({
        writes: [{
            update: {
                name,
                fields: encode({
                    buyerUid: buyer.localId,
                    sellerUid: '',
                    item: 'Sample headphones',
                    offerCents: 8100,
                    offeredBy: 'BUYER',
                    revision: 0,
                    accepted: false,
                }),
            },
            currentDocument: { exists: false },
            updateTransforms: [{ fieldPath: 'createdAt', setToServerValue: 'REQUEST_TIME' }],
        }],
    }),
    });
}

await createDeal();

await call(`${firestore}/${room}`, null, 403, 'Signed-out callers cannot read a deal');
await call(`${firestore}/liveDeals`, seller, 403, 'Room discovery by listing is denied');
await call(`${firestore}/${room}`, seller, 200, 'Seller can open the unclaimed code');
await update(seller, { sellerUid: seller.localId }, 200, 'Seller claims the invite');
await call(`${firestore}/${room}`, outsider, 403, 'A third guest cannot read a joined deal');
await update(outsider, { sellerUid: outsider.localId }, 403, 'A third guest cannot replace the seller');
await update(buyer, { offerCents: 8200, offeredBy: 'BUYER', revision: 1 }, 403, 'Only the responder can counter');
await update(seller, { buyerLimitCents: 9000, offeredBy: 'SELLER', revision: 1 }, 403, 'Private limits cannot be written');
await update(seller, { offerCents: 8400, offeredBy: 'SELLER', revision: 1 }, 200, 'Seller counters');
await update(buyer, { accepted: true, revision: 1 }, 403, 'A stale revision cannot accept an offer');
await update(buyer, { offerCents: 8300, accepted: true, revision: 2 }, 403, 'Acceptance cannot alter the offer');
await update(buyer, { accepted: true, revision: 2 }, 200, 'Buyer accepts the exact counter');
await update(seller, { offerCents: 8500, offeredBy: 'SELLER', revision: 3 }, 403, 'Accepted deals cannot be changed');
const final = await call(`${firestore}/${room}`, seller, 200, 'Seller sees the agreement');
assert.equal((await final.json()).fields.offerCents.integerValue, '8400');
const buyerInboxQuery = { method: 'POST', body: JSON.stringify({ structuredQuery: {
    from: [{ collectionId: 'liveDeals' }],
    where: { fieldFilter: { field: { fieldPath: 'buyerUid' }, op: 'EQUAL', value: encodeValue(buyer.localId) } },
} }) };
const buyerInbox = await call(`${firestore}:runQuery`, buyer, 200, 'Buyer can list their own Live Deals inbox', buyerInboxQuery);
const [received] = await buyerInbox.json();
assert.equal(received.document.name, name);
assert.equal(received.document.fields.offeredBy.stringValue, 'SELLER');
await call(`${firestore}:runQuery`, outsider, 403, 'Another buyer cannot list this buyer’s Live Deals', buyerInboxQuery);

function commit(user, writes, expected, label) {
    return call(`${firestore}:commit`, user, expected, label, {
        method: 'POST',
        body: JSON.stringify({ writes }),
    });
}

function write(path, fields, isCreate = false) {
    return {
        update: { name: `${name}/${path}`, fields: encode(fields) },
        ...(isCreate ? { currentDocument: { exists: false } } : { updateMask: { fieldPaths: Object.keys(fields) } }),
    };
}

const match = 'dealMatch/round';
const matchFields = {
    revision: 0,
    first: { priceCents: 8100, terms: 'Pickup today' },
    second: { priceCents: 8400, terms: 'Include the charger' },
    result: -2,
    buyerVoted: false,
    sellerVoted: false,
    buyerConfirmed: false,
    sellerConfirmed: false,
};
const changeMatch = (user, patch, expected, label) => commit(user, [write(match, patch)], expected, label);
const vote = (user, role, options, expected, label) => commit(user, [
    write(`matchVotes/${role}`, { options }, true),
    write(match, { [`${role.toLowerCase()}Voted`]: true }),
], expected, label);

async function openMatch() {
    room = `liveDeals/${randomUUID().replaceAll('-', '')}`;
    name = `${database}/documents/${room}`;
    await createDeal();
    await update(seller, { sellerUid: seller.localId }, 200, 'Seller joins a Deal Match room');
    await commit(outsider, [write(match, matchFields, true)], 403, 'Outsiders cannot create a match');
    await commit(buyer, [write(match, matchFields, true)], 200, 'Participant shares two immutable options');
}

await openMatch();
await update(seller, { accepted: true, revision: 1 }, 403, 'A live match blocks parallel acceptance');
await call(`${firestore}/${room}/${match}`, outsider, 403, 'Outsiders cannot read the match');
await changeMatch(buyer, { buyerVoted: true }, 403, 'Voting requires an atomic private vote');
await vote(buyer, 'BUYER', [1, 1], 403, 'Duplicate choices are rejected');
await vote(seller, 'BUYER', [1], 403, 'A seller cannot vote for the buyer');
await vote(buyer, 'BUYER', [0, 1], 200, 'Buyer privately selects both options');
await call(`${firestore}/${room}/matchVotes/BUYER`, seller, 403, 'Seller cannot read buyer choices');
await changeMatch(buyer, { result: 1 }, 403, 'The result waits for both participants');
await vote(seller, 'SELLER', [1], 200, 'Seller privately selects the second option');
await call(`${firestore}/${room}/matchVotes/SELLER`, buyer, 403, 'Buyer cannot read seller choices');
await changeMatch(seller, { result: 0 }, 403, 'A participant cannot force a different match');
await changeMatch(buyer, { result: -1 }, 403, 'A participant cannot suppress an existing match');
await changeMatch(buyer, { result: 1 }, 200, 'Only the common option can be published');
await changeMatch(buyer, { sellerConfirmed: true }, 403, 'Buyer cannot confirm for the seller');
await changeMatch(buyer, { buyerConfirmed: true }, 200, 'Buyer confirms the matched terms');
await changeMatch(seller, { sellerConfirmed: true }, 200, 'Seller confirms the matched terms');
await changeMatch(seller, { result: -3 }, 403, 'A confirmed agreement cannot be abandoned');

await openMatch();
await vote(buyer, 'BUYER', [], 200, 'Buyer can decline both options');
await vote(seller, 'SELLER', [0], 200, 'Seller submits an option');
await changeMatch(seller, { result: -1 }, 200, 'A disjoint round reveals no match');
await update(seller, { offerCents: 8200, offeredBy: 'SELLER', revision: 1 }, 200, 'Negotiation resumes after no match');
await changeMatch(buyer, { ...matchFields, revision: 1 }, 403, 'Each deal has at most one match round');

const openFilter = { fieldFilter: {
    field: { fieldPath: 'open' },
    op: 'EQUAL',
    value: { booleanValue: true },
} };
const cutoffFilter = { fieldFilter: {
    field: { fieldPath: 'createdAt' },
    op: 'GREATER_THAN',
    value: { timestampValue: new Date(Date.now() - 86_340_000).toISOString() },
} };

function querySellerBoard(user, filters, limit, expected, label) {
    return call(`${firestore}:runQuery`, user, expected, label, {
        method: 'POST',
        body: JSON.stringify({ structuredQuery: {
            from: [{ collectionId: 'sellerRequests' }],
            where: { compositeFilter: { op: 'AND', filters } },
            orderBy: [{ field: { fieldPath: 'createdAt' }, direction: 'DESCENDING' }],
            limit,
        } }),
    });
}

function directRequestFixture() {
    const code = randomUUID().replaceAll('-', '');
    const roomPath = `liveDeals/${code}`;
    const boardPath = `sellerRequests/${code}`;
    const buildWrite = (path, fields, updateMask) => ({
        update: { name: `${database}/documents/${path}`, fields: encode(fields) },
        ...(updateMask ? { updateMask: { fieldPaths: Object.keys(fields) } } : {
            currentDocument: { exists: false },
            updateTransforms: [{ fieldPath: 'createdAt', setToServerValue: 'REQUEST_TIME' }],
        }),
    });
    const board = { buyerUid: buyer.localId, item: 'Headphones', openingCents: 8100, open: true };
    return {
        roomPath,
        boardPath,
        buildWrite,
        roomCreate: buildWrite(roomPath, {
            buyerUid: buyer.localId, sellerUid: '', item: 'Headphones', offerCents: 8100,
            offeredBy: 'BUYER', revision: 0, accepted: false, directRequest: true,
        }),
        boardCreate: buildWrite(boardPath, board),
        offer: user => buildWrite(roomPath, {
            sellerUid: user.localId, offerCents: 8400, offeredBy: 'SELLER', revision: 1,
        }, true),
        close: buildWrite(boardPath, { open: false }, true),
    };
}

const approved = await guest({email: `${randomUUID()}@example.com`, password: randomUUID()});
const approval = {
    update: {name: `${database}/documents/sellerAccounts/${approved.localId}`, fields: encode({enabled: true})},
};
const direct = directRequestFixture();
await commit(buyer, [direct.roomCreate], 403, 'A direct room requires its listing in the same batch');
await commit(buyer, [direct.boardCreate], 403, 'A listing requires its direct room in the same batch');
await commit(buyer, [direct.roomCreate, direct.boardCreate], 200, 'Buyer publishes a code-free seller request');
await call(`${firestore}/${direct.roomPath}`, seller, 403, 'Board members cannot use the code to preview the direct room');
await call(`${firestore}/${direct.boardPath}`, null, 403, 'Anonymous requests cannot read the board');
await call(`${firestore}/${direct.boardPath}`, approved, 403, 'An account without seller approval cannot view a request');
await commit(approved, [approval], 403, 'A client cannot grant its own seller access');
await commit({idToken: 'owner'}, [approval], 200, 'An administrator grants seller access');
await call(`${firestore}/sellerAccounts/${approved.localId}`, approved, 200, 'Seller can check their own approval');
await call(`${firestore}/sellerAccounts/${approved.localId}`, seller, 403, 'Guests cannot inspect seller approvals');
await call(`${firestore}/${direct.boardPath}`, approved, 200, 'An approved seller can view a listed request');
await querySellerBoard(approved, [openFilter], 30, 403, 'The board query must exclude expired requests');
await querySellerBoard(approved, [openFilter, cutoffFilter], 31, 403, 'Board queries are limited to 30 results');
const visibleBoard = await querySellerBoard(approved, [openFilter, cutoffFilter], 30, 200,
    'A bounded query can list open and unexpired requests');
assert.equal((await visibleBoard.json()).filter(row => row.document).length, 1);
await commit(buyer, [direct.offer(buyer), direct.close], 403, 'A buyer cannot make their own seller offer');
await commit(seller, [direct.offer(seller), direct.close], 403, 'A guest cannot claim a direct request');
await commit(approved, [direct.offer(approved)], 403, 'Seller cannot claim a room without closing its listing');
await commit(approved, [direct.close], 403, 'Seller cannot close a listing without making a valid offer');
await commit(approved, [direct.offer(approved), direct.close], 200, 'Approved seller offers directly without an invite');
await commit(outsider, [direct.offer(outsider), direct.close], 403, 'A second seller cannot replace the first');
await call(`${firestore}/${direct.boardPath}`, outsider, 403, 'Closed listings are no longer visible');
const joined = await call(`${firestore}/${direct.roomPath}`, approved, 200, 'The responding seller can open the private deal');
assert.equal((await joined.json()).fields.offerCents.integerValue, '8400');
await call(`${firestore}/${direct.roomPath}`, outsider, 403, 'The direct deal remains private');

const expired = directRequestFixture();
const expiredTimestamp = { timestampValue: new Date(Date.now() - 90_000_000).toISOString() };
for (const write of [expired.roomCreate, expired.boardCreate]) {
    write.update.fields.createdAt = expiredTimestamp;
    delete write.updateTransforms;
}
await commit({ idToken: 'owner' }, [expired.roomCreate, expired.boardCreate], 200, 'Seed an expired emulator listing');
await call(`${firestore}/${expired.boardPath}`, approved, 403, 'Expired listings cannot be opened directly');
await commit(approved, [expired.offer(approved), expired.close], 403, 'Expired requests cannot be claimed');

const marketListingId = randomUUID().replaceAll('-', '').slice(0, 20);
const marketOfferIdA = randomUUID().replaceAll('-', '').slice(0, 20);
const marketOfferIdB = randomUUID().replaceAll('-', '').slice(0, 20);
const inventoryPath = `marketListings/${marketListingId}`;
const inventory = { sellerUid: approved.localId, sellerName: 'Test shop', name: 'Keyboard',
    priceCents: 1200, stock: 1, active: true };
const createMarket = (path, fields) => ({
    update: { name: `${database}/documents/${path}`, fields: encode(fields) },
    currentDocument: { exists: false },
});
const updateMarket = (path, fields) => ({
    update: { name: `${database}/documents/${path}`, fields: encode(fields) },
    updateMask: { fieldPaths: Object.keys(fields) },
});
const marketOffer = (id, actor) => ({
    ...createMarket(`marketOffers/${id}`, {
        listingId: marketListingId, buyerUid: actor.localId, sellerUid: approved.localId,
        sellerName: inventory.sellerName, name: inventory.name, quantity: 1,
        unitCents: 1100, status: 'pending',
    }),
    updateTransforms: [{ fieldPath: 'createdAt', setToServerValue: 'REQUEST_TIME' }],
});
await commit(buyer, [createMarket(inventoryPath, { ...inventory, sellerUid: buyer.localId })], 403, 'Guests cannot publish seller stock');
await commit(approved, [createMarket(inventoryPath, inventory)], 200, 'Approved seller publishes owned stock');
await commit(approved, [marketOffer(marketOfferIdA, approved)], 403, 'Seller cannot purchase their own listing');
await commit(buyer, [marketOffer(marketOfferIdA, buyer)], 200, 'Buyer sends offer to the chosen seller');
await commit(outsider, [marketOffer(marketOfferIdB, outsider)], 200, 'A second buyer may offer before stock is reserved');
await call(`${firestore}/marketOffers/${marketOfferIdA}`, outsider, 403, 'Other buyers cannot inspect the offer');
const marketQuery = (user, collectionId, fieldPath, value, expected, label) =>
    call(`${firestore}:runQuery`, user, expected, label, {
        method: 'POST',
        body: JSON.stringify({ structuredQuery: {
            from: [{ collectionId }],
            where: { fieldFilter: { field: { fieldPath }, op: 'EQUAL', value: encodeValue(value) } },
        } }),
    });
await marketQuery(buyer, 'marketListings', 'active', true, 200, 'Buyers can browse published products');
await marketQuery(approved, 'marketListings', 'sellerUid', approved.localId, 200, 'Seller can load owned inventory');
await marketQuery(buyer, 'marketOffers', 'buyerUid', buyer.localId, 200, 'Buyer can load their sent offers');
await marketQuery(approved, 'marketOffers', 'sellerUid', approved.localId, 200, 'Seller can load their inbox');
const acceptA = updateMarket(`marketOffers/${marketOfferIdA}`, { status: 'accepted' });
const acceptB = updateMarket(`marketOffers/${marketOfferIdB}`, { status: 'accepted' });
const reserveA = updateMarket(inventoryPath, { stock: 0, lastReservationId: marketOfferIdA });
await commit(buyer, [acceptA], 403, 'Buyer cannot confirm for the seller');
await commit(approved, [acceptA], 403, 'Seller confirmation requires a stock reservation');
await commit(approved, [acceptA, acceptB, reserveA], 403, 'One reservation cannot confirm two offers');
await commit(approved, [acceptA, reserveA], 200, 'Agreement atomically reserves stock');
const fakePaid = updateMarket(`marketOffers/${marketOfferIdA}`, { paymentStatus: 'paid' });
await commit(buyer, [fakePaid], 403, 'Buyer cannot mark their offer paid');
await commit(approved, [fakePaid], 403, 'Seller cannot mark their offer paid');
await commit(buyer, [createMarket(`marketPayments/${marketOfferIdA}`, { captureId: 'fake' })], 403,
    'Clients cannot create a provider payment record');
await commit({ idToken: 'owner' }, [fakePaid], 200, 'Payment backend marks the verified offer paid');
const paidQuery = await call(`${firestore}:runQuery`, buyer, 200, 'Buyer can load their paid marketplace orders', {
    method: 'POST',
    body: JSON.stringify({ structuredQuery: {
        from: [{ collectionId: 'marketOffers' }],
        where: { compositeFilter: { op: 'AND', filters: [
            { fieldFilter: { field: { fieldPath: 'buyerUid' }, op: 'EQUAL', value: encodeValue(buyer.localId) } },
            { fieldFilter: { field: { fieldPath: 'paymentStatus' }, op: 'EQUAL', value: encodeValue('paid') } },
        ] } },
    } }),
});
assert.deepEqual((await paidQuery.json()).map(row => row.document?.name?.split('/').at(-1)), [marketOfferIdA]);
await commit(approved, [acceptB, updateMarket(inventoryPath, { stock: 0, lastReservationId: marketOfferIdB })],
    403, 'A later acceptance cannot oversell the last unit');
