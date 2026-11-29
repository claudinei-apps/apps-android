package br.teste.android;

import android.content.Context;
import android.net.http.SslCertificate;
import android.os.Build;
import android.os.Bundle;

import java.io.InputStream;
import java.net.URL;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;
import java.util.Enumeration;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/**
 * Aparelhos com Android antigo não conhecem os certificados raiz atuais.
 * Aqui o próprio app confere o certificado do site com: as raízes do aparelho + as raízes atuais
 * guardadas no app (assets/raizes.pem), com checagem do nome do site. Só se passar nessa conferncia
 * completa e for o MESMO certificado que a tela recebeu, a tela é liberada.
 */
public final class Confianca {
    private Confianca() {}

    public static String ultimoErro = "";
    private static SSLContext contexto;

    public static byte[] bytesDoCertificado(SslCertificate c) {
        if (c == null) return null;
        try {
            if (Build.VERSION.SDK_INT >= 29 && c.getX509Certificate() != null) {
                return c.getX509Certificate().getEncoded();
            }
        } catch (Exception ignored) {
        }
        try {
            Bundle b = SslCertificate.saveState(c);
            return b == null ? null : b.getByteArray("x509-certificate");
        } catch (Exception e) {
            return null;
        }
    }

    public static String sha256(byte[] dados) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(dados);
            StringBuilder sb = new StringBuilder();
            for (byte x : h) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static synchronized SSLContext contexto(Context ctx) throws Exception {
        if (contexto != null) return contexto;
        KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
        ks.load(null, null);
        int n = 0;
        // raízes que o aparelho já tem
        try {
            KeyStore sis = KeyStore.getInstance("AndroidCAStore");
            sis.load(null, null);
            Enumeration<String> al = sis.aliases();
            while (al.hasMoreElements()) {
                String a = al.nextElement();
                Certificate c = sis.getCertificate(a);
                if (c != null) ks.setCertificateEntry("sis" + (n++), c);
            }
        } catch (Exception ignored) {
        }
        // raízes atuais guardadas no app
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        InputStream in = ctx.getAssets().open("raizes.pem");
        try {
            Collection<? extends Certificate> cs = cf.generateCertificates(in);
            for (Certificate c : cs) ks.setCertificateEntry("app" + (n++), c);
        } finally {
            in.close();
        }
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ks);
        SSLContext sc = SSLContext.getInstance("TLS");
        sc.init(null, tmf.getTrustManagers(), null);
        contexto = sc;
        return sc;
    }

    /** Roda fora da tela (usa a internet). true = o certificado esperado é legítimo para este site. */
    public static boolean confere(Context ctx, String host, String digitalEsperada) {
        HttpsURLConnection con = null;
        try {
            URL u = new URL("https://" + host + "/api/status.php?client=pos");
            con = (HttpsURLConnection) u.openConnection();
            con.setSSLSocketFactory(contexto(ctx).getSocketFactory());
            con.setConnectTimeout(12000);
            con.setReadTimeout(12000);
            con.setUseCaches(false);
            con.connect(); // aqui valida a cadeia e o nome do site
            Certificate[] cs = con.getServerCertificates();
            if (cs == null || cs.length == 0) {
                ultimoErro = "servidor sem certificado";
                return false;
            }
            String d = sha256(cs[0].getEncoded());
            if (!d.equals(digitalEsperada)) {
                ultimoErro = "certificado diferente do esperado";
                return false;
            }
            ultimoErro = "";
            return true;
        } catch (Throwable e) {
            ultimoErro = String.valueOf(e.getMessage());
            return false;
        } finally {
            if (con != null) try { con.disconnect(); } catch (Exception ignored) {}
        }
    }
}
