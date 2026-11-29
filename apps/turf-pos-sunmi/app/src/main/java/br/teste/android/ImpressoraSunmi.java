package br.teste.android;

import android.content.Context;

import com.sunmi.peripheral.printer.InnerPrinterCallback;
import com.sunmi.peripheral.printer.InnerPrinterManager;
import com.sunmi.peripheral.printer.SunmiPrinterService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Impressora interna Sunmi, com comandos ESC/POS (papel 58 mm = 32 colunas). */
public final class ImpressoraSunmi {
    private static SunmiPrinterService servico;
    private static final String TRACO = "--------------------------------";

    public static void ligar(Context ctx) {
        try {
            InnerPrinterManager.getInstance().bindService(ctx.getApplicationContext(), new InnerPrinterCallback() {
                @Override
                protected void onConnected(SunmiPrinterService s) {
                    servico = s;
                }

                @Override
                protected void onDisconnected() {
                    servico = null;
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static boolean pronta() {
        return servico != null;
    }

    private static String ascii(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replaceAll("[^\\x20-\\x7e]", "?");
    }

    private static String dinheiro(long centavos) {
        return String.format(new Locale("pt", "BR"), "R$ %,.2f", centavos / 100.0);
    }

    private static String pad(String s, int n) {
        StringBuilder b = new StringBuilder(s);
        while (b.length() < n) b.append(' ');
        return b.toString();
    }

    private static class Cupom {
        final ByteArrayOutputStream o = new ByteArrayOutputStream();
        Cupom() { cmd(0x1b, 0x40); }
        void cmd(int... b) { for (int x : b) o.write(x); }
        void centro(boolean on) { cmd(0x1b, 0x61, on ? 1 : 0); }
        void negrito(boolean on) { cmd(0x1b, 0x45, on ? 1 : 0); }
        void grande(boolean on) { cmd(0x1d, 0x21, on ? 0x11 : 0x00); }
        /** Texto mais alto (dobra a altura e mantém as 32 colunas). */
        void alto(boolean on) { cmd(0x1d, 0x21, on ? 0x01 : 0x00); }
        void linha(String t) {
            byte[] b = ascii(t).getBytes();
            o.write(b, 0, b.length);
            o.write(0x0a);
        }
        byte[] fim() { cmd(0x0a, 0x0a, 0x0a, 0x0a); return o.toByteArray(); }
    }

    private static String enviar(byte[] dados) {
        SunmiPrinterService s = servico;
        if (s == null) return "Impressora da maquininha n\u00e3o encontrada.";
        try {
            s.sendRAWData(dados, null);
            return null;
        } catch (Throwable e) {
            return "Falha na impressora: " + e.getMessage();
        }
    }

    /** Devolve null se deu certo, ou a mensagem de erro. */
    public static String imprimirTicket(JSONObject t) {
        Cupom c = new Cupom();
        c.centro(true);
        c.negrito(true); c.grande(true); c.linha("TURF WORLD"); c.grande(false); c.negrito(false);
        String ponto = t.optString("ponto", "");
        c.alto(true);
        if (!ponto.isEmpty()) c.linha(ponto);
        c.linha(new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(new Date()));
        c.linha("CORRIDA " + t.optString("corrida", ""));
        c.alto(false);
        c.centro(false);
        c.linha(TRACO);
        c.alto(true);
        c.linha("CAVALO   APOSTA   ODDS");
        JSONArray ls = t.optJSONArray("lines");
        if (ls != null) {
            for (int i = 0; i < ls.length(); i++) {
                JSONObject l = ls.optJSONObject(i);
                if (l == null) continue;
                long st = Math.round(l.optLong("stake_cents", 0) / 100.0);
                c.linha(pad(String.valueOf(l.optInt("horse")), 9) + pad(String.valueOf(st), 9) + l.opt("odd"));
            }
        }
        c.alto(false);
        c.linha(TRACO);
        c.negrito(true);
        c.alto(true);
        c.linha("TICKET " + t.optString("ticketId", ""));
        c.linha("TOTAL " + dinheiro(t.optLong("total_stake_cents", 0)));
        c.alto(false);
        c.negrito(false);
        return enviar(c.fim());
    }

    public static String imprimirLeitura(JSONObject t) {
        Cupom c = new Cupom();
        c.centro(true);
        c.negrito(true); c.grande(true); c.linha("TURF WORLD"); c.grande(false);
        c.linha("LEITURA"); c.negrito(false);
        String ponto = t.optString("ponto", "");
        if (!ponto.isEmpty()) c.linha(ponto);
        c.linha(t.optString("data", ""));
        c.centro(false);
        c.linha(TRACO);
        JSONArray ls = t.optJSONArray("lines");
        if (ls != null) for (int i = 0; i < ls.length(); i++) c.linha(ls.optString(i));
        c.linha(TRACO);
        return enviar(c.fim());
    }

    public static String teste() {
        Cupom c = new Cupom();
        c.centro(true);
        c.negrito(true); c.linha("TURF WORLD"); c.negrito(false);
        c.linha("TESTE DE IMPRESSAO OK");
        c.linha(new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(new Date()));
        return enviar(c.fim());
    }
}
