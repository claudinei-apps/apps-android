package br.teste.android;

import android.content.Context;
import android.content.SharedPreferences;

/** Configuracoes guardadas no aparelho. */
public final class Prefs {
    public static final String HOST_PRINCIPAL = "https://bingo90.apostabrasil.online";
    public static final String HOST_RESERVA = "https://bingo.turfkeno.online";
    public static final String CAMINHO_POS = "/onlinegames/bingo-pix/pos.php";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("bingo_a930_qr", Context.MODE_PRIVATE);
    }

    public static String host(Context c) { return sp(c).getString("host", HOST_PRINCIPAL); }
    public static void setHost(Context c, String v) { sp(c).edit().putString("host", v).apply(); }

    /** Endereco Bluetooth da impressora (vazio = escolher sozinho). */
    public static String bt(Context c) { return sp(c).getString("bt", ""); }
    public static void setBt(Context c, String v) { sp(c).edit().putString("bt", v).apply(); }

    /** Jeito de imprimir o QR nas cartelas (0 = ainda nao escolhido: imprime o link em texto). */
    public static int metodo(Context c) { return sp(c).getInt("metodo", 0); }
    public static void setMetodo(Context c, int v) { sp(c).edit().putInt("metodo", v).apply(); }

    public static boolean viuTeste(Context c) { return sp(c).getBoolean("viuTeste", false); }
    public static void setViuTeste(Context c) { sp(c).edit().putBoolean("viuTeste", true).apply(); }
}
