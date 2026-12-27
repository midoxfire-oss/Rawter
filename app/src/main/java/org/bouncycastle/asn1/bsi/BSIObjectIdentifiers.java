package org.bouncycastle.asn1.bsi;

// Minimal stand-in for the bcutil class of the same name: bcutil cannot
// be packaged with bcprov on Android (duplicate IANAObjectIdentifiers),
// and BCJSSE only needs these OID constants from it. Values are the
// standard registered OIDs, identical to Bouncy Castle's.
import org.bouncycastle.asn1.ASN1ObjectIdentifier;

public interface BSIObjectIdentifiers {
    ASN1ObjectIdentifier bsi_de = new ASN1ObjectIdentifier("0.4.0.127.0.7");
    ASN1ObjectIdentifier id_ecc = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1");
    ASN1ObjectIdentifier ecdsa_plain_signatures = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1");
    ASN1ObjectIdentifier ecdsa_plain_SHA1 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.1");
    ASN1ObjectIdentifier ecdsa_plain_SHA224 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.2");
    ASN1ObjectIdentifier ecdsa_plain_SHA256 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.3");
    ASN1ObjectIdentifier ecdsa_plain_SHA384 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.4");
    ASN1ObjectIdentifier ecdsa_plain_SHA512 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.5");
    ASN1ObjectIdentifier ecdsa_plain_RIPEMD160 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.6");
    ASN1ObjectIdentifier ecdsa_plain_SHA3_224 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.8");
    ASN1ObjectIdentifier ecdsa_plain_SHA3_256 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.9");
    ASN1ObjectIdentifier ecdsa_plain_SHA3_384 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.10");
    ASN1ObjectIdentifier ecdsa_plain_SHA3_512 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.4.1.11");
    ASN1ObjectIdentifier algorithm = new ASN1ObjectIdentifier("0.4.0.127.0.7.1");
    ASN1ObjectIdentifier ecka_eg = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1");
    ASN1ObjectIdentifier ecka_eg_X963kdf = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.1");
    ASN1ObjectIdentifier ecka_eg_X963kdf_SHA1 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.1.1");
    ASN1ObjectIdentifier ecka_eg_X963kdf_SHA224 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.1.2");
    ASN1ObjectIdentifier ecka_eg_X963kdf_SHA256 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.1.3");
    ASN1ObjectIdentifier ecka_eg_X963kdf_SHA384 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.1.4");
    ASN1ObjectIdentifier ecka_eg_X963kdf_SHA512 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.1.5");
    ASN1ObjectIdentifier ecka_eg_X963kdf_RIPEMD160 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.1.6");
    ASN1ObjectIdentifier ecka_eg_SessionKDF = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.2");
    ASN1ObjectIdentifier ecka_eg_SessionKDF_3DES = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.2.1");
    ASN1ObjectIdentifier ecka_eg_SessionKDF_AES128 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.2.2");
    ASN1ObjectIdentifier ecka_eg_SessionKDF_AES192 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.2.3");
    ASN1ObjectIdentifier ecka_eg_SessionKDF_AES256 = new ASN1ObjectIdentifier("0.4.0.127.0.7.1.1.5.1.2.4");
}
