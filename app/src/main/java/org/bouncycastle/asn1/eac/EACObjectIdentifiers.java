package org.bouncycastle.asn1.eac;

// Minimal stand-in for the bcutil class of the same name: bcutil cannot
// be packaged with bcprov on Android (duplicate IANAObjectIdentifiers),
// and BCJSSE only needs these OID constants from it. Values are the
// standard registered OIDs, identical to Bouncy Castle's.
import org.bouncycastle.asn1.ASN1ObjectIdentifier;

public interface EACObjectIdentifiers {
    ASN1ObjectIdentifier bsi_de = new ASN1ObjectIdentifier("0.4.0.127.0.7");
    ASN1ObjectIdentifier id_PK = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.1");
    ASN1ObjectIdentifier id_PK_DH = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.1.1");
    ASN1ObjectIdentifier id_PK_ECDH = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.1.2");
    ASN1ObjectIdentifier id_CA = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.3");
    ASN1ObjectIdentifier id_CA_DH = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.3.1");
    ASN1ObjectIdentifier id_CA_DH_3DES_CBC_CBC = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.3.1.1");
    ASN1ObjectIdentifier id_CA_ECDH = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.3.2");
    ASN1ObjectIdentifier id_CA_ECDH_3DES_CBC_CBC = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.3.2.1");
    ASN1ObjectIdentifier id_TA = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2");
    ASN1ObjectIdentifier id_TA_RSA = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.1");
    ASN1ObjectIdentifier id_TA_RSA_v1_5_SHA_1 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.1.1");
    ASN1ObjectIdentifier id_TA_RSA_v1_5_SHA_256 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.1.2");
    ASN1ObjectIdentifier id_TA_RSA_PSS_SHA_1 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.1.3");
    ASN1ObjectIdentifier id_TA_RSA_PSS_SHA_256 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.1.4");
    ASN1ObjectIdentifier id_TA_RSA_v1_5_SHA_512 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.1.5");
    ASN1ObjectIdentifier id_TA_RSA_PSS_SHA_512 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.1.6");
    ASN1ObjectIdentifier id_TA_ECDSA = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.2");
    ASN1ObjectIdentifier id_TA_ECDSA_SHA_1 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.2.1");
    ASN1ObjectIdentifier id_TA_ECDSA_SHA_224 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.2.2");
    ASN1ObjectIdentifier id_TA_ECDSA_SHA_256 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.2.3");
    ASN1ObjectIdentifier id_TA_ECDSA_SHA_384 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.2.4");
    ASN1ObjectIdentifier id_TA_ECDSA_SHA_512 = new ASN1ObjectIdentifier("0.4.0.127.0.7.2.2.2.2.5");
    ASN1ObjectIdentifier id_EAC_ePassport = new ASN1ObjectIdentifier("0.4.0.127.0.7.3.1.2.1");
}
