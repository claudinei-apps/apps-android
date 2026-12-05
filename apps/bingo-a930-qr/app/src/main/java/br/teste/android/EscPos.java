package br.teste.android;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.text.Normalizer;

/** Monta os bytes ESC/POS: texto da cartela + QR por um dos 7 jeitos. */
public final class EscPos {
    private EscPos() {}

    public static final int METODOS = 7;
    private static final int COLUNAS = 32;

    static final byte[] INIT = {0x1B, 0x40};
    static final byte[] CENTRO = {0x1B, 0x61, 1};
    static final byte[] ESQUERDA = {0x1B, 0x61, 0};
    static final byte[] NEGRITO = {0x1B, 0x45, 1};
    static final byte[] NORMAL = {0x1B, 0x45, 0, 0x1D, 0x21, 0};
    static final byte[] DUPLO = {0x1D, 0x21, 0x11};

    public static String nome(int m) {
        switch (m) {
            case 1: return "QR nativo da impressora";
            case 2: return "Imagem ESC * (24 pontos)";
            case 3: return "Imagem GS v 0";
            case 4: return "Imagem ESC * segura (7 bits)";
            case 5: return "Imagem GS v 0 segura (7 bits)";
            case 6: return "Blocos de texto (CP437)";
            case 7: return "Blocos de texto (UTF-8)";
            default: return "Sem QR (so o link)";
        }
    }

    static void w(ByteArrayOutputStream o, byte[] b) { o.write(b, 0, b.length); }

    static String ascii(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replaceAll("[^\\x20-\\x7E\\n]", "");
    }

    static void txt(ByteArrayOutputStream o, String s) {
        byte[] b = (ascii(s) + "\n").getBytes(Charset.forName("US-ASCII"));
        o.write(b, 0, b.length);
    }

    static void par(ByteArrayOutputStream o, String a, String b) {
        a = ascii(a); b = ascii(b);
        int sp = Math.max(1, COLUNAS - a.length() - b.length());
        StringBuilder sb = new StringBuilder(a);
        for (int i = 0; i < sp; i++) sb.append(' ');
        txt(o, sb.append(b).toString());
    }

    // ---------------- QR ----------------

    public static void qr(ByteArrayOutputStream o, String url, int metodo) throws Exception {
        if (metodo < 1 || metodo > METODOS) {
            w(o, ESQUERDA);
            txt(o, url);
            return;
        }
        if (metodo == 1) { qrNativo(o, url); return; }
        boolean[][] m = Qr.matriz(url);
        int n = m.length;
        switch (metodo) {
            case 2: escStar24(o, Qr.pontos(m, Qr.modulo(n, 2, 370, 8), 2, 376), false); break;
            case 3: gsv0(o, Qr.pontos(m, Qr.modulo(n, 2, 380, 8), 2, 384), false); break;
            case 4: escStar24(o, Qr.pontos(m, Qr.modulo(n, 2, 370, 8), 2, 376), true); break;
            case 5: gsv0(o, Qr.pontos(m, Qr.modulo(n, 2, 330, 8), 2, 336), true); break;
            case 6: blocos(o, m, false); break;
            case 7: blocos(o, m, true); break;
            default: txt(o, url);
        }
        w(o, ESQUERDA);
    }

    private static void qrNativo(ByteArrayOutputStream o, String url) {
        byte[] d = url.getBytes(Charset.forName("UTF-8"));
        w(o, CENTRO);
        w(o, new byte[]{0x1D, 0x28, 0x6B, 4, 0, 49, 65, 50, 0});
        w(o, new byte[]{0x1D, 0x28, 0x6B, 3, 0, 49, 67, 6});
        w(o, new byte[]{0x1D, 0x28, 0x6B, 3, 0, 49, 69, 48});
        int len = d.length + 3;
        w(o, new byte[]{0x1D, 0x28, 0x6B, (byte) (len & 0xFF), (byte) ((len >> 8) & 0xFF), 49, 80, 48});
        w(o, d);
        w(o, new byte[]{0x1D, 0x28, 0x6B, 3, 0, 49, 81, 48});
        o.write('\n');
        w(o, ESQUERDA);
    }

    /** ESC * 33. seteBits: nenhum byte passa de 127 (linha branca fina a cada 8 pontos). */
    static void escStar24(ByteArrayOutputStream o, boolean[][] p, boolean seteBits) {
        int h = p.length, w = p[0].length;
        int porFaixa = seteBits ? 21 : 24;
        o.write(0x1B); o.write(0x33); o.write(24);
        for (int y0 = 0; y0 < h; y0 += porFaixa) {
            o.write(0x1B); o.write(0x2A); o.write(33);
            o.write(w & 0xFF); o.write((w >> 8) & 0xFF);
            for (int x = 0; x < w; x++) {
                for (int k = 0; k < 3; k++) {
                    int b = 0;
                    for (int bit = 0; bit < 8; bit++) {
                        int yy;
                        if (seteBits) {
                            if (bit == 0) continue;
                            yy = y0 + k * 7 + (bit - 1);
                        } else {
                            yy = y0 + k * 8 + bit;
                        }
                        if (yy < h && p[yy][x]) b |= (0x80 >> bit);
                    }
                    o.write(b);
                }
            }
            o.write('\n');
        }
        o.write(0x1B); o.write(0x32);
    }

    /** GS v 0. seteBits: nenhum byte passa de 127 (coluna branca fina a cada 8 pontos). */
    static void gsv0(ByteArrayOutputStream o, boolean[][] p, boolean seteBits) {
        int h = p.length, w = p[0].length;
        int px = seteBits ? 7 : 8;
        int bpr = (w + px - 1) / px;
        int maxFaixa = seteBits ? 120 : 240;
        for (int y0 = 0; y0 < h; y0 += maxFaixa) {
            int bh = Math.min(maxFaixa, h - y0);
            o.write(0x1D); o.write(0x76); o.write(0x30); o.write(0);
            o.write(bpr & 0xFF); o.write((bpr >> 8) & 0xFF);
            o.write(bh & 0xFF); o.write((bh >> 8) & 0xFF);
            for (int y = y0; y < y0 + bh; y++) {
                for (int bx = 0; bx < bpr; bx++) {
                    int b = 0;
                    for (int k = 0; k < px; k++) {
                        int x = bx * px + k;
                        if (x < w && p[y][x]) b |= seteBits ? (0x40 >> k) : (0x80 >> k);
                    }
                    o.write(b);
                }
            }
        }
    }

    /** QR feito com caracteres de meio bloco, fonte pequena (B). */
    static void blocos(ByteArrayOutputStream o, boolean[][] m, boolean utf8) {
        int n = m.length;
        w(o, CENTRO);
        w(o, new byte[]{0x1B, 0x4D, 1});
        w(o, new byte[]{0x1B, 0x33, 17});
        o.write('\n');
        Charset u8 = Charset.forName("UTF-8");
        for (int y = 0; y < n; y += 2) {
            for (int x = 0; x < n; x++) {
                boolean a = m[y][x];
                boolean b = y + 1 < n && m[y + 1][x];
                if (utf8) {
                    String c = a && b ? "\u2588" : a ? "\u2580" : b ? "\u2584" : " ";
                    byte[] bb = c.getBytes(u8);
                    o.write(bb, 0, bb.length);
                } else {
                    o.write(a && b ? 0xDB : a ? 0xDF : b ? 0xDC : 0x20);
                }
            }
            o.write('\n');
        }
        o.write('\n');
        w(o, new byte[]{0x1B, 0x32});
        w(o, new byte[]{0x1B, 0x4D, 0});
        w(o, ESQUERDA);
    }

    // ---------------- folhas ----------------

    private static void avanco(ByteArrayOutputStream o) {
        for (int i = 0; i < 5; i++) o.write('\n');
    }

    public static byte[] teste(int metodo, String url) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        w(o, INIT);
        w(o, CENTRO); w(o, NEGRITO);
        txt(o, "TESTE " + metodo);
        w(o, NORMAL);
        txt(o, nome(metodo));
        w(o, ESQUERDA);
        qr(o, url, metodo);
        w(o, INIT);
        w(o, CENTRO);
        txt(o, "FIM DO TESTE " + metodo);
        w(o, ESQUERDA);
        avanco(o);
        return o.toByteArray();
    }

    private static String dois(String v) {
        String t = v == null ? "" : v.trim();
        if (t.startsWith("C")) t = t.substring(1);
        return t.length() == 1 ? "0" + t : t;
    }

    public static byte[] cartela(JSONObject t, int metodo) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        w(o, INIT);
        boolean resumo = "BINGO_SUMMARY".equals(t.optString("receiptKind"));
        String linha = "--------------------------------";
        w(o, CENTRO); w(o, NEGRITO);
        txt(o, t.optString("tenant"));
        w(o, NORMAL);
        txt(o, t.optString("salePoint", t.optString("point")));
        txt(o, linha);
        w(o, DUPLO); txt(o, "BINGO 90"); w(o, NORMAL);
        w(o, NEGRITO);
        txt(o, resumo ? t.optInt("quantity") + " CARTELAS - " + t.optString("ticketId") : "CARTELA " + t.optString("ticketId"));
        w(o, NORMAL);
        w(o, ESQUERDA);
        par(o, "SORTEIO #" + t.optString("round"), t.optString("drawDate"));
        txt(o, linha);
        JSONArray arr = resumo ? t.optJSONArray("cardIds") : t.optJSONArray("numbers");
        if (arr != null) {
            int cols = resumo ? 3 : 5;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                sb.append(dois(arr.optString(i)));
                if ((i + 1) % cols == 0 || i == arr.length() - 1) {
                    w(o, CENTRO); w(o, resumo ? NEGRITO : DUPLO);
                    txt(o, sb.toString());
                    sb.setLength(0);
                } else sb.append(resumo ? "   " : " ");
            }
            w(o, NORMAL); w(o, ESQUERDA);
        }
        txt(o, linha);
        w(o, NEGRITO); par(o, "VALOR", t.optString("bet")); w(o, NORMAL);
        par(o, "PAGAMENTO", t.optString("paymentMethod"));
        par(o, "SITUACAO", t.optString("statusText"));
        if (t.optBoolean("isReprint")) {
            w(o, CENTRO); w(o, NEGRITO);
            txt(o, "REIMPRESSAO - COPIA " + t.optInt("copyNumber"));
            w(o, NORMAL);
            txt(o, t.optString("printLabel"));
            w(o, ESQUERDA);
        }
        JSONArray pr = t.optJSONArray("paytablePrizes");
        if (pr != null && pr.length() > 0) {
            txt(o, linha);
            w(o, CENTRO); txt(o, t.optString("paytableTitle", "PREMIOS")); w(o, ESQUERDA);
            for (int i = 0; i < pr.length(); i++) {
                JSONObject p = pr.optJSONObject(i);
                if (p == null) continue;
                int m = p.optInt("matches");
                par(o, m == 4 ? "QUADRA" : m == 5 ? "QUINA" : m == 15 ? "CARTELA CHEIA" : m + " ACERTOS", p.optString("amount"));
            }
        }
        String url = t.optString("validationUrl");
        if (!url.isEmpty()) {
            txt(o, linha);
            w(o, CENTRO); w(o, NEGRITO); txt(o, "CONFIRA SEU PREMIO"); w(o, NORMAL);
            txt(o, "Aponte a camera do celular");
            w(o, ESQUERDA);
            qr(o, url, metodo);
            w(o, INIT);
        }
        avanco(o);
        return o.toByteArray();
    }
}
