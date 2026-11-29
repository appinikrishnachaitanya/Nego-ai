package com.nego.ai.trust

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * A device-signed, cryptographically verifiable cap on what Nego is allowed
 * to pay — inspired by Google's Agent Payments Protocol (AP2, donated to the
 * FIDO Alliance, still v0.2 as of 2026), where an agent's intent is only
 * enforceable once a signed "mandate" commits to it. AP2 itself is explicitly
 * early: agent identity and mandate revocation are still open problems
 * industry-wide. This is a deliberately small, honest slice of that idea —
 * not a claim of AP2 compliance.
 *
 * The critical property this preserves: the mandate's [maxAmountCents] is
 * set from the Buyer Agent's already-local, already-deterministic decision
 * (see [com.nego.ai.ai.NegoAgents.buyerAgentDecide]) — never from the LLM's
 * generated text. The model can draft an explanation; it can never sign a
 * payment. Only this device's private key, held in the Android Keystore
 * (non-exportable — it never leaves secure hardware, let alone the device),
 * can do that.
 */
/**
 * OPEN: signed by the human up front — "my agent may settle this for at most X".
 * CLOSED: signed once the agent actually lands a deal — must sit inside an OPEN cap.
 * Mirrors AP2's human-not-present open/closed mandate split.
 */
enum class MandateType { OPEN, CLOSED }

data class PaymentMandate(
    val offerId: String,
    val productName: String,
    val maxAmountCents: Int,
    val type: MandateType = MandateType.CLOSED,
    val issuedAtMs: Long = System.currentTimeMillis(),
) {
    /** Canonical, order-stable string that is actually signed/verified. */
    fun canonical(): String =
        "type=$type;offer=$offerId;product=$productName;max=$maxAmountCents;issued=$issuedAtMs"
}

data class SignedMandate(
    val mandate: PaymentMandate,
    val signatureBase64: String,
    val publicKeyBase64: String,
)

/**
 * Wraps Android Keystore so the signing key is generated once, lives in
 * hardware-backed storage where the device supports it, and is never
 * extractable — the same "private by construction" property the AI layer
 * already has, applied to the money-moving step.
 */
object MandateAuthority {
    private const val ALIAS = "nego-buyer-mandate-key"
    private const val KEYSTORE = "AndroidKeyStore"

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun ensureKeyPair() {
        val store = keyStore()
        if (store.containsAlias(ALIAS)) return

        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
        )
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .build()
        generator.initialize(spec)
        generator.generateKeyPair()
    }

    fun sign(mandate: PaymentMandate): SignedMandate {
        ensureKeyPair()
        val store = keyStore()
        val privateKey = store.getKey(ALIAS, null) as java.security.PrivateKey
        val publicKey = store.getCertificate(ALIAS).publicKey

        val signature = Signature.getInstance("SHA256withECDSA").apply {
            initSign(privateKey)
            update(mandate.canonical().toByteArray())
        }.sign()

        return SignedMandate(
            mandate = mandate,
            signatureBase64 = Base64.encodeToString(signature, Base64.NO_WRAP),
            publicKeyBase64 = Base64.encodeToString(publicKey.encoded, Base64.NO_WRAP),
        )
    }

    /**
     * The check that makes autopilot safe: a CLOSED mandate is only valid if
     * both signatures verify and it settles inside the OPEN cap the human
     * signed, for the same offer.
     */
    fun closedWithinOpen(open: SignedMandate, closed: SignedMandate): Boolean =
        open.mandate.type == MandateType.OPEN &&
            closed.mandate.type == MandateType.CLOSED &&
            open.mandate.offerId == closed.mandate.offerId &&
            closed.mandate.maxAmountCents <= open.mandate.maxAmountCents &&
            verify(open) && verify(closed)

    /** Re-verifies a mandate's signature — what a backend would do once it accepts mandates over the wire. */
    fun verify(signed: SignedMandate): Boolean = runCatching {
        val store = keyStore()
        val publicKey = store.getCertificate(ALIAS).publicKey
        Signature.getInstance("SHA256withECDSA").apply {
            initVerify(publicKey)
            update(signed.mandate.canonical().toByteArray())
        }.verify(Base64.decode(signed.signatureBase64, Base64.NO_WRAP))
    }.getOrDefault(false)
}
