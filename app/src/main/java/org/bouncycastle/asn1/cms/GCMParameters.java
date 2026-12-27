package org.bouncycastle.asn1.cms;

// Minimal stand-in for the bcutil class of the same name: bcutil cannot be
// packaged with bcprov on Android (duplicate IANAObjectIdentifiers), and
// BCJSSE only needs this parameter holder from it.
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1Object;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.ASN1Primitive;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.DEROctetString;
import org.bouncycastle.asn1.DERSequence;

public class GCMParameters extends ASN1Object {
    private final byte[] nonce;
    private final int icvLen;

    public static GCMParameters getInstance(Object obj) {
        if (obj instanceof GCMParameters) {
            return (GCMParameters) obj;
        }
        if (obj != null) {
            return new GCMParameters(ASN1Sequence.getInstance(obj));
        }
        return null;
    }

    private GCMParameters(ASN1Sequence seq) {
        this.nonce = ASN1OctetString.getInstance(seq.getObjectAt(0)).getOctets();
        this.icvLen = ASN1Integer.getInstance(seq.getObjectAt(1)).intValueExact();
    }

    public GCMParameters(byte[] nonce, int icvLen) {
        this.nonce = nonce;
        this.icvLen = icvLen;
    }

    public byte[] getNonce() {
        return nonce;
    }

    public int getIcvLen() {
        return icvLen;
    }

    @Override
    public ASN1Primitive toASN1Primitive() {
        return new DERSequence(new DEROctetString(nonce), ASN1Integer.valueOf(icvLen));
    }
}
