package org.bouncycastle.asn1.rosstandart;

// Minimal stand-in for the bcutil class of the same name: bcutil cannot
// be packaged with bcprov on Android (duplicate IANAObjectIdentifiers),
// and BCJSSE only needs these OID constants from it. Values are the
// standard registered OIDs, identical to Bouncy Castle's.
import org.bouncycastle.asn1.ASN1ObjectIdentifier;

public interface RosstandartObjectIdentifiers {
    ASN1ObjectIdentifier rosstandart = new ASN1ObjectIdentifier("1.2.643.7");
    ASN1ObjectIdentifier id_tc26 = new ASN1ObjectIdentifier("1.2.643.7.1");
    ASN1ObjectIdentifier id_tc26_gost_3411_12_256 = new ASN1ObjectIdentifier("1.2.643.7.1.1.2.2");
    ASN1ObjectIdentifier id_tc26_gost_3411_12_512 = new ASN1ObjectIdentifier("1.2.643.7.1.1.2.3");
    ASN1ObjectIdentifier id_tc26_hmac_gost_3411_12_256 = new ASN1ObjectIdentifier("1.2.643.7.1.1.4.1");
    ASN1ObjectIdentifier id_tc26_hmac_gost_3411_12_512 = new ASN1ObjectIdentifier("1.2.643.7.1.1.4.2");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_256 = new ASN1ObjectIdentifier("1.2.643.7.1.1.1.1");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_512 = new ASN1ObjectIdentifier("1.2.643.7.1.1.1.2");
    ASN1ObjectIdentifier id_tc26_signwithdigest_gost_3410_12_256 = new ASN1ObjectIdentifier("1.2.643.7.1.1.3.2");
    ASN1ObjectIdentifier id_tc26_signwithdigest_gost_3410_12_512 = new ASN1ObjectIdentifier("1.2.643.7.1.1.3.3");
    ASN1ObjectIdentifier id_tc26_agreement = new ASN1ObjectIdentifier("1.2.643.7.1.1.6");
    ASN1ObjectIdentifier id_tc26_agreement_gost_3410_12_256 = new ASN1ObjectIdentifier("1.2.643.7.1.1.6.1");
    ASN1ObjectIdentifier id_tc26_agreement_gost_3410_12_512 = new ASN1ObjectIdentifier("1.2.643.7.1.1.6.2");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_256_paramSet = new ASN1ObjectIdentifier("1.2.643.7.1.2.1.1");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_256_paramSetA = new ASN1ObjectIdentifier("1.2.643.7.1.2.1.1.1");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_256_paramSetB = new ASN1ObjectIdentifier("1.2.643.7.1.2.1.1.2");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_256_paramSetC = new ASN1ObjectIdentifier("1.2.643.7.1.2.1.1.3");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_256_paramSetD = new ASN1ObjectIdentifier("1.2.643.7.1.2.1.1.4");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_512_paramSet = new ASN1ObjectIdentifier("1.2.643.7.1.2.1.2");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_512_paramSetA = new ASN1ObjectIdentifier("1.2.643.7.1.2.1.2.1");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_512_paramSetB = new ASN1ObjectIdentifier("1.2.643.7.1.2.1.2.2");
    ASN1ObjectIdentifier id_tc26_gost_3410_12_512_paramSetC = new ASN1ObjectIdentifier("1.2.643.7.1.2.1.2.3");
    ASN1ObjectIdentifier id_tc26_gost_28147_param_Z = new ASN1ObjectIdentifier("1.2.643.7.1.2.5.1.1");
}
