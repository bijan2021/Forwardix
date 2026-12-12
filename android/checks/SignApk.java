import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.List;

public final class SignApk {
    public static void main(String[] args) throws Exception {
        char[] password = "android".toCharArray();
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(Path.of(args[0]))) {
            store.load(input, password);
        }
        String alias = "forwardixdebug";
        var certificate = (X509Certificate) store.getCertificate(alias);
        var key = (PrivateKey) store.getKey(alias, password);
        var signer = new ApkSigner.SignerConfig.Builder("Forwardix", key, List.of(certificate)).build();
        File output = new File(args[2]);
        new ApkSigner.Builder(List.of(signer)).setInputApk(new File(args[1])).setOutputApk(output)
                .setMinSdkVersion(26).setV1SigningEnabled(false).setV2SigningEnabled(true)
                .setV3SigningEnabled(true).build().sign();
        var result = new ApkVerifier.Builder(output).setMinCheckedPlatformVersion(26).build().verify();
        if (!result.isVerified() || !result.isVerifiedUsingV2Scheme() || !result.isVerifiedUsingV3Scheme()) {
            throw new IllegalStateException("APK verification failed: " + result.getAllErrors());
        }
        System.out.println("APK verified using signature schemes v2 and v3.");
    }
}
