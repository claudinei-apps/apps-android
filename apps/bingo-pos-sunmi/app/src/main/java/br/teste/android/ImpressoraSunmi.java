package br.teste.android;

import android.content.Context;
import android.graphics.Bitmap;

import com.sunmi.peripheral.printer.InnerPrinterCallback;
import com.sunmi.peripheral.printer.InnerPrinterManager;
import com.sunmi.peripheral.printer.SunmiPrinterService;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;

/** Impressora do comprovante: interna Sunmi (58 mm = 384 pontos) ou Bluetooth escolhida no menu. */
public final class ImpressoraSunmi {
    private ImpressoraSunmi() {}

    private static volatile SunmiPrinterService servico;
    private static Context app;
    public static final int LARGURA = 384;

    public static void ligar(Context ctx) {
        app = ctx.getApplicationContext();
        try {
            InnerPrinterManager.getInstance().bindService(app, new InnerPrinterCallback() {
                @Override
                protected void onConnected(SunmiPrinterService s) { servico = s; }

                @Override
                protected void onDisconnected() { servico = null; }
            });
        } catch (Throwable ignored) {
        }
    }

    /** Espera até 4 s pela impressora (roda fora da tela). */
    private static SunmiPrinterService esperar() {
        if (servico == null && app != null) ligar(app);
        for (int i = 0; i < 40 && servico == null; i++) {
            try { Thread.sleep(100); } catch (InterruptedException e) { break; }
        }
        return servico;
    }

    /** Converte a imagem em comandos de impressão, em faixas de 128 linhas. */
    private static byte[] raster(Bitmap bmp) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0x1b); o.write(0x40);
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int bpl = (w + 7) / 8;
        int[] px = new int[w];
        for (int y0 = 0; y0 < h; y0 += 128) {
            int rows = Math.min(128, h - y0);
            o.write(0x1d); o.write(0x76); o.write(0x30); o.write(0x00);
            o.write(bpl & 0xff); o.write((bpl >> 8) & 0xff);
            o.write(rows & 0xff); o.write((rows >> 8) & 0xff);
            for (int y = y0; y < y0 + rows; y++) {
                bmp.getPixels(px, 0, w, 0, y, w, 1);
                for (int bx = 0; bx < bpl; bx++) {
                    int b = 0;
                    for (int bit = 0; bit < 8; bit++) {
                        int x = bx * 8 + bit;
                        if (x < w) {
                            int c = px[x];
                            int lum = (((c >> 16) & 0xff) * 3 + ((c >> 8) & 0xff) * 6 + (c & 0xff)) / 10;
                            if (lum < 128) b |= (0x80 >> bit);
                        }
                    }
                    o.write(b);
                }
            }
        }
        o.write(0x0a); o.write(0x0a); o.write(0x0a);
        return o.toByteArray();
    }

    private static String enviar(Bitmap bmp) {
        try {
            String id = app == null ? SeletorImpressora.SUNMI : SeletorImpressora.atualId(app);
            if (id.startsWith("BT:")) {
                return SeletorImpressora.enviarBluetooth(id.substring(3), raster(bmp));
            }
            SunmiPrinterService s = esperar();
            if (s == null) return "Impressora da maquininha não encontrada.";
            try {
                s.sendRAWData(raster(bmp), null);
                return null;
            } catch (Throwable e) {
                return "Falha na impressora: " + e.getMessage();
            }
        } finally {
            bmp.recycle();
        }
    }

    /** Devolve null se deu certo, ou a mensagem de erro. */
    public static String imprimirTicket(Context ctx, JSONObject t) {
        return enviar(ReceiptRenderer.ticket(t, LARGURA));
    }

    public static String teste(String url) {
        return enviar(ReceiptRenderer.test(LARGURA, url));
    }
}
