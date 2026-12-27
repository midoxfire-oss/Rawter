package org.bouncycastle.asn1.edec;

// Minimal stand-in for the bcutil class of the same name: bcutil cannot
// be packaged with bcprov on Android (duplicate IANAObjectIdentifiers),
// and BCJSSE only needs these OID constants from it. Values are the
// standard registered OIDs, identical to Bouncy Castle's.
import org.bouncycastle.asn1.ASN1ObjectIdentifier;

public interface EdECObjectIdentifiers {
    ASN1ObjectIdentifier id_edwards_curve_algs = new ASN1ObjectIdentifier("1.3.101");
    ASN1ObjectIdentifier id_X25519 = new ASN1ObjectIdentifier("1.3.101.110");
    ASN1ObjectIdentifier id_X448 = new ASN1ObjectIdentifier("1.3.101.111");
    ASN1ObjectIdentifier id_Ed25519 = new ASN1ObjectIdentifier("1.3.101.112");
    ASN1ObjectIdentifier id_Ed448 = new ASN1ObjectIdentifier("1.3.101.113");
}
