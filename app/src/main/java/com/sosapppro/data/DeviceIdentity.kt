package com.sosapppro.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.sosapppro.domain.*
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

interface IdentitySigner { val nodeId: String; fun sign(body: SosBody): SignedSos }

class DeviceIdentity : IdentitySigner {
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private val alias = "sos-device-identity-v1"
    init {
        if (!store.containsAlias(alias)) KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").run {
            initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).build())
            generateKeyPair()
        }
    }
    private val publicBytes get() = store.getCertificate(alias).publicKey.encoded
    override val nodeId get() = fingerprint(publicBytes)
    override fun sign(body: SosBody): SignedSos {
        validateBody(body)
        val bytes = Signature.getInstance("SHA256withECDSA").run {
            initSign(store.getKey(alias, null) as java.security.PrivateKey)
            update(body.canonicalBytes()); sign()
        }
        return SignedSos(body, Base64.getEncoder().encodeToString(publicBytes), Base64.getEncoder().encodeToString(bytes))
    }
}
