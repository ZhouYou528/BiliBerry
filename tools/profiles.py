"""Bind BC TLS directly to the two standard SEC profiles, without a named-curve
registry, class initializer, anonymous holder, or X9 encoder on the lookup path.
The source archive is hash-checked in vendor.py. The desktop suite compares both
profiles to the two unmodified reference tables in the full JAR.
"""
import re
PREFIX='src/org/bouncycastle/'
SEC=PREFIX+'asn1/sec/'
JAVA=SEC+'BiliTlsCurves.java'
TLS=PREFIX+'crypto/tls/TlsECCUtils.java'
KEY=PREFIX+'crypto/util/PublicKeyFactory.java'
GROUPS=('secp256r1','secp384r1')

def select_profiles(data):
    src=data.decode('utf-8').replace('\r\n','\n')
    result=['''package org.bouncycastle.asn1.sec;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.math.ec.ECCurve;
import org.bouncycastle.math.ec.ECPoint;
import org.bouncycastle.math.ec.ECConstants;
import org.bouncycastle.math.field.FiniteFields;
import org.bouncycastle.util.encoders.Hex;
import bcjavastub.math.BigInteger;
public final class BiliTlsCurves {
    public interface Progress { void mark(String stage); }
    private static void step(Progress p,String s) { if(p!=null)p.mark(s); }
''']
    for begin in ['private static ECCurve configureCurve(', 'private static BigInteger fromHex(']:
        start=src.index('    '+begin)
        result.append(src[start:src.index('\n    }',start)+6]+'\n')
    for group in GROUPS:
        start=src.index('    static X9ECParametersHolder '+group+' = ')
        start=src.index('            BigInteger p = fromHex(',start)
        end=src.index('            return new X9ECParameters(curve, G, n, h, S);',start)
        body=src[start:end]
        # Pass the identical uncompressed bytes to BC's decoder just as X9ECPoint
        # would. ECDomainParameters itself performs the usual normalization.
        body=re.sub(r'(?m)^\s*//[^\n]*\n','\n',body)
        if body.count('X9ECPoint G = new X9ECPoint(curve, Hex.decode(')!=1:raise ValueError(group)
        before,after=body.split('X9ECPoint G = new X9ECPoint(curve, ')
        if not after.strip().endswith('));'):raise ValueError('Unexpected point expression')
        check='ECCurve curve = configureCurve('
        if before.count(check)!=1:raise ValueError('Missing SEC curve')
        before=before.replace(check,'''step(log,"E04 field");
            FiniteFields.getPrimeField(p);
            step(log,"E05 ECCurve.Fp");
            '''+check)
        result.append('    private static ECDomainParameters '+group+'(Progress log) {\n')
        result.append('''            step(log,"E02 ECConstants");
            if(ECConstants.ONE==null)throw new IllegalStateException("ECConstants");
            step(log,"E03 SEC data");
''')
        # Use only BC's shipped implementations. Keep the generic SEC profile
        # independent for self-test and VMs unable to load the specialized class.
        factory='configureCurve(new ECCurve.Fp(p, a, b, n, h))'
        if before.count(factory)!=1:raise ValueError('unexpected SEC factory')
        before=before.replace(factory,'log == null ? optimized("'+group+'") : null')
        before+='if(curve==null)curve='+factory+';\n            '
        result.append(before+'step(log,"E06 point bytes");\n            byte[] encoded = '+after.strip()[:-2]+';\n')
        result.append('''            step(log,"E07 decodePoint");
            ECPoint point=curve.decodePoint(encoded);
            step(log,"E08 domain");
            return new ECDomainParameters(curve, point, n, h, S);
    }
''')
    result.append('''
    public static ECDomainParameters load(String name,Progress log) {
        if ("secp256r1".equals(name)) return secp256r1(log);
        if ("secp384r1".equals(name)) return secp384r1(log);
        return null;
    }
    private static ECCurve optimized(String name){
        try { return BiliNamed.create(name); }
        catch(Error e){
            String type=e.getClass().getName();
            if(type.endsWith("NoClassDefFoundError") || type.endsWith("VerifyError"))return null;
            throw e;
        }
    }
    // Cache only public domain parameters. No key pairs or TLS sessions.
    private static ECDomainParameters p256,p384;
    public static synchronized ECDomainParameters getByName(String name) {
        if ("secp256r1".equals(name)){
            if(p256==null)p256=load(name,null);
            return p256;
        }
        if ("secp384r1".equals(name)){
            if(p384==null)p384=load(name,null);
            return p384;
        }
        return null;
    }
    public static ECDomainParameters getByOID(ASN1ObjectIdentifier oid) {
        if (SECObjectIdentifiers.secp256r1.equals(oid)) return secp256r1(null);
        if (SECObjectIdentifiers.secp384r1.equals(oid)) return secp384r1(null);
        return null;
    }
}
final class BiliNamed {
    static ECCurve create(String name){
        if("secp256r1".equals(name))return new org.bouncycastle.math.ec.custom.sec.SecP256R1Curve();
        if("secp384r1".equals(name))return new org.bouncycastle.math.ec.custom.sec.SecP384R1Curve();
        return null;
    }
}
''')
    return ''.join(result).encode('utf-8')

def bind_profiles(item,data):
    if item not in (TLS,KEY):return data
    src=data.decode('utf-8').replace('\r\n','\n')
    src=src.replace('import org.bouncycastle.crypto.ec.CustomNamedCurves;',
                    'import org.bouncycastle.asn1.sec.BiliTlsCurves;')
    if item==TLS:
        begin=src.index('X9ECParameters ecP = CustomNamedCurves.getByName(curveName);')
        end=src.index('\n    }',begin)
        src=src[:begin]+'return BiliTlsCurves.getByName(curveName);'+src[end:]
    else:
        begin=src.index('x9 = CustomNamedCurves.getByOID(oid);')
        end=src.index('\n            }',begin)
        src=src[:begin]+'''ECDomainParameters selected = BiliTlsCurves.getByOID(oid);
                if (selected == null) throw new IOException("Unsupported EC certificate");
                dParams = new ECNamedDomainParameters(oid, selected.getCurve(), selected.getG(),
                    selected.getN(), selected.getH(), selected.getSeed());'''+src[end:]
        src=src.replace("new X9ECPoint(x9.getCurve(), key)", "new X9ECPoint(dParams.getCurve(), key)")
    return src.encode('utf-8')
