package br.teste.android;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.EnumMap;
import java.util.Map;

/** Rodada 2: a impressora le texto no padrao chines (GBK) e engole imagens. */
public final class TestesA930 {
    private TestesA930() {}

    public static final int TOTAL = 7;
    /** Endereco curto, so letras maiusculas (cabe num QR pequeno). */
    public static final String URL_CURTA = "HTTPS://BINGO90.APOSTABRASIL.ONLINE/T/0123456789ABCDEF0123456789ABCDEF-12345";

    private static final Charset GBK = Charset.forName("GBK");
    private static final String CHEIO = "\u2588";
    private static final String METADE = "\u258C";

    public static String nome(int t) {
        switch (t) {
            case 1: return "Formato dos blocos";
            case 2: return "QR com blocos (espaco normal)";
            case 3: return "QR com blocos (linhas coladas 24)";
            case 4: return "QR com blocos (linhas coladas 0)";
            case 5: return "Quadrado preto GS v 0";
            case 6: return "Quadrado preto ESC * 33";
            case 7: return "Quadrado preto ESC * 0";
            default: return "";
        }
    }

    private static void w(ByteArrayOutputStream o, byte[] b) { o.write(b, 0, b.length); }

    private static void g(ByteArrayOutputStream o, String s) {
        byte[] b = s.getBytes(GBK);
        o.write(b, 0, b.length);
    }

    private static String rep(String s, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(s);
        return b.toString();
    }

    private static void inicio(ByteArrayOutputStream o, int t) {
        w(o, EscPos.INIT);
        w(o, EscPos.CENTRO);
        EscPos.txt(o, "TESTE " + t + " - " + nome(t));
        w(o, EscPos.ESQUERDA);
    }

    private static void fim(ByteArrayOutputStream o, int t) {
        w(o, EscPos.INIT);
        w(o, EscPos.CENTRO);
        EscPos.txt(o, "FIM DO TESTE " + t);
        w(o, EscPos.ESQUERDA);
        for (int i = 0; i < 4; i++) o.write('\n');
    }

    public static byte[] montar(int t) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        inicio(o, t);
        switch (t) {
            case 1: glifos(o); break;
            case 2: qrBlocos(o, -1); break;
            case 3: qrBlocos(o, 24); break;
            case 4: qrBlocos(o, 0); break;
            case 5: quadradoGsv0(o); break;
            case 6: quadradoEscStar(o, 33); break;
            case 7: quadradoEscStar(o, 0); break;
            default: break;
        }
        fim(o, t);
        return o.toByteArray();
    }

    private static void glifos(ByteArrayOutputStream o) {
        String[][] l = {{"A", CHEIO}, {"B", METADE}, {"C", "\u2584"}, {"D", "\u25A0"}};
        for (String[] x : l) {
            g(o, x[0] + " " + rep(x[1], 8) + "|\n");
            g(o, x[0] + " " + rep(x[1], 8) + "|\n");
        }
        EscPos.txt(o, "E: A com linhas coladas (24)");
        w(o, new byte[]{0x1B, 0x33, 24});
        g(o, "E " + rep(CHEIO, 8) + "|\n");
        g(o, "E " + rep(CHEIO, 8) + "|\n");
        w(o, new byte[]{0x1B, 0x32});
        EscPos.txt(o, "F: A com linhas coladas (0)");
        w(o, new byte[]{0x1B, 0x33, 0});
        g(o, "F " + rep(CHEIO, 8) + "|\n");
        g(o, "F " + rep(CHEIO, 8) + "|\n");
        w(o, new byte[]{0x1B, 0x32});
        EscPos.txt(o, "G: regua de 32 letras");
        EscPos.txt(o, "12345678901234567890123456789012");
        g(o, rep(CHEIO, 16) + "\n");
    }

    private static boolean[][] matrizCurta() throws Exception {
        Map<EncodeHintType, Object> h = new EnumMap<>(EncodeHintType.class);
        h.put(EncodeHintType.MARGIN, 0);
        h.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.L);
        BitMatrix m = new QRCodeWriter().encode(URL_CURTA, BarcodeFormat.QR_CODE, 0, 0, h);
        boolean[][] r = new boolean[m.getHeight()][m.getWidth()];
        for (int y = 0; y < m.getHeight(); y++) for (int x = 0; x < m.getWidth(); x++) r[y][x] = m.get(x, y);
        return r;
    }

    /** Cada modulo = meia letra de largura x uma linha de altura. Usa espaco, meio bloco e bloco cheio. */
    public static void qrBlocos(ByteArrayOutputStream o, int espaco) throws Exception {
        boolean[][] m = matrizCurta();
        int n = m.length;
        String pad = rep(" ", Math.max(0, (32 - n) / 2));
        if (espaco >= 0) w(o, new byte[]{0x1B, 0x33, (byte) espaco});
        o.write('\n');
        for (int y = 0; y < n; y++) {
            StringBuilder sb = new StringBuilder(pad);
            int x = 0;
            while (x < n) {
                if (!m[y][x]) { sb.append(' '); x++; continue; }
                boolean prox = x + 1 < n && m[y][x + 1];
                sb.append(prox ? CHEIO : METADE);
                x += 2;
            }
            g(o, sb.append('\n').toString());
        }
        o.write('\n');
        w(o, new byte[]{0x1B, 0x32});
        EscPos.txt(o, "QR de " + n + " quadradinhos");
    }

    private static void quadradoGsv0(ByteArrayOutputStream o) {
        int bpr = 8, h = 64;
        w(o, new byte[]{0x1D, 0x76, 0x30, 0, (byte) bpr, 0, (byte) h, 0});
        for (int i = 0; i < bpr * h; i++) o.write(0xFF);
        EscPos.txt(o, "DEPOIS DA IMAGEM");
    }

    private static void quadradoEscStar(ByteArrayOutputStream o, int modo) {
        int w = 64;
        int bytesCol = modo == 33 ? 3 : 1;
        int faixas = modo == 33 ? 3 : 8;
        for (int f = 0; f < faixas; f++) {
            o.write(0x1B); o.write(0x2A); o.write(modo); o.write(w); o.write(0);
            for (int i = 0; i < w * bytesCol; i++) o.write(0xFF);
            o.write('\n');
        }
        EscPos.txt(o, "DEPOIS DA IMAGEM");
    }
}
