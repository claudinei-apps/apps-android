package br.teste.android;

import android.graphics.Bitmap;
import android.graphics.Color;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

/** Gera o QR Code (modulos) e versoes em pontos/imagem. */
public final class Qr {
    private Qr() {}

    /** Matriz do QR, 1 posicao por modulo, sem borda. */
    public static boolean[][] matriz(String texto) throws Exception {
        Map<EncodeHintType, Object> h = new EnumMap<>(EncodeHintType.class);
        h.put(EncodeHintType.MARGIN, 0);
        h.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.L);
        h.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        BitMatrix m = new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, 0, 0, h);
        int w = m.getWidth(), hh = m.getHeight();
        boolean[][] r = new boolean[hh][w];
        for (int y = 0; y < hh; y++) for (int x = 0; x < w; x++) r[y][x] = m.get(x, y);
        return r;
    }

    public static int modulo(int n, int borda, int largura, int max) {
        return Math.max(1, Math.min(max, largura / (n + 2 * borda)));
    }

    /** Imagem em pontos (linhas x colunas), centralizada numa largura total. */
    public static boolean[][] pontos(boolean[][] m, int mod, int borda, int larguraTotal) {
        int n = m.length;
        int lado = (n + 2 * borda) * mod;
        int w = Math.max(lado, larguraTotal);
        int off = (w - lado) / 2;
        boolean[][] p = new boolean[lado][w];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (!m[y][x]) continue;
                int py = (borda + y) * mod, px = off + (borda + x) * mod;
                for (int a = 0; a < mod; a++) for (int b = 0; b < mod; b++) p[py + a][px + b] = true;
            }
        }
        return p;
    }

    public static Bitmap bitmap(String texto, int mod, int borda) throws Exception {
        boolean[][] p = pontos(matriz(texto), mod, borda, 0);
        int h = p.length, w = p[0].length;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = p[y][x] ? Color.BLACK : Color.WHITE;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.setPixels(px, 0, w, 0, 0, w, h);
        return b;
    }
}
