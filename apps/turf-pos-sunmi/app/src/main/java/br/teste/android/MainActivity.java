package br.teste.android;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.SslErrorHandler;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Turf World POS para maquininhas Sunmi com Android antigo. */
public class MainActivity extends Activity {
    private static final String HOST = "corrida.turfkeno.online";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService rede = Executors.newSingleThreadExecutor();
    private final ExecutorService fila = Executors.newSingleThreadExecutor();
    private final Set<String> jaImpressos = new HashSet<>();

    private SharedPreferences prefs;
    private FrameLayout raiz;
    private WebView web;
    private LinearLayout telaErro;
    private TextView txtErro, txtContagem;
    private boolean erroNaCarga;
    private String digitalAprovada = "";
    private int segundos;
    private final Runnable relogio = new Runnable() {
        @Override public void run() {
            if (telaErro == null || telaErro.getVisibility() != View.VISIBLE) return;
            segundos--;
            if (segundos <= 0) { recarregar(); return; }
            txtContagem.setText("Tentando de novo em " + segundos + " segundos...");
            ui.postDelayed(this, 1000);
        }
    };
    private int toquesCanto, toquesVoltar;
    private long ultimoCanto, ultimoVoltar;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("turf", MODE_PRIVATE);
        ImpressoraSunmi.ligar(this);
        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.rgb(10, 30, 110));
        setContentView(raiz);
        if (ponto().isEmpty()) pedirPonto(); else abrirPos();
    }

    private String ponto() { return prefs.getString("ponto", ""); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView texto(String t, int tam, int cor) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextSize(tam); v.setTextColor(cor); v.setGravity(Gravity.CENTER);
        v.setPadding(dp(8), dp(6), dp(8), dp(6));
        return v;
    }

    // ---------- tela do código do ponto ----------
    private void pedirPonto() {
        if (web != null) { raiz.removeAllViews(); web.destroy(); web = null; }
        raiz.removeAllViews();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(dp(24), dp(24), dp(24), dp(24));
        TextView t = texto("TURF WORLD", 30, Color.YELLOW);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        l.addView(t);
        l.addView(texto("Digite o código do ponto (ou cole o link da POS):", 16, Color.WHITE));
        final EditText ed = new EditText(this);
        ed.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ed.setSingleLine(true);
        ed.setTextColor(Color.BLACK);
        ed.setBackgroundColor(Color.WHITE);
        ed.setPadding(dp(10), dp(10), dp(10), dp(10));
        ed.setText(ponto());
        l.addView(ed, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView aviso = texto("", 14, Color.rgb(255, 140, 140));
        l.addView(aviso);
        Button ok = new Button(this);
        ok.setText("SALVAR E ABRIR");
        ok.setOnClickListener(v -> {
            String c = extrairPonto(ed.getText().toString());
            if (!c.matches("[A-Za-z0-9]{4,40}")) { aviso.setText("Código inválido."); return; }
            prefs.edit().putString("ponto", c).apply();
            abrirPos();
        });
        l.addView(ok);
        raiz.addView(l, new FrameLayout.LayoutParams(-1, -1));
    }

    private static String extrairPonto(String s) {
        s = s == null ? "" : s.trim();
        int i = s.indexOf("ponto=");
        if (i >= 0) {
            s = s.substring(i + 6);
            int f = s.indexOf('&');
            if (f >= 0) s = s.substring(0, f);
        }
        return s.trim();
    }

    // ---------- POS ----------
    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface", "ClickableViewAccessibility"})
    private void abrirPos() {
        raiz.removeAllViews();
        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setUserAgentString(ws.getUserAgentString() + " TurfPOS-Sunmi/1");
        CookieManager.getInstance().setAcceptCookie(true);
        web.addJavascriptInterface(new Ponte(), "TurfPrinter");
        web.setWebViewClient(new Cliente());
        web.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN && e.getX() < dp(60) && e.getY() < dp(60)) {
                long agora = System.currentTimeMillis();
                toquesCanto = (agora - ultimoCanto < 1500) ? toquesCanto + 1 : 1;
                ultimoCanto = agora;
                if (toquesCanto >= 5) { toquesCanto = 0; menu(); }
            }
            return false;
        });
        raiz.addView(web, new FrameLayout.LayoutParams(-1, -1));
        montarTelaErro();
        recarregar();
    }

    private String urlPos() { return "https://" + HOST + "/pos/?ponto=" + Uri.encode(ponto()); }

    private void recarregar() {
        ui.removeCallbacks(relogio);
        if (telaErro != null) telaErro.setVisibility(View.GONE);
        if (web != null) web.loadUrl(urlPos());
    }

    private void montarTelaErro() {
        telaErro = new LinearLayout(this);
        telaErro.setOrientation(LinearLayout.VERTICAL);
        telaErro.setGravity(Gravity.CENTER);
        telaErro.setBackgroundColor(Color.rgb(10, 30, 110));
        telaErro.setPadding(dp(20), dp(20), dp(20), dp(20));
        telaErro.setClickable(true);
        TextView t = texto("TURF WORLD", 30, Color.YELLOW);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        telaErro.addView(t);
        txtErro = texto("", 16, Color.WHITE);
        telaErro.addView(txtErro);
        txtContagem = texto("", 15, Color.WHITE);
        telaErro.addView(txtContagem);
        LinearLayout bts = new LinearLayout(this);
        bts.setGravity(Gravity.CENTER);
        Button tentar = new Button(this);
        tentar.setText("TENTAR DE NOVO");
        tentar.setOnClickListener(v -> recarregar());
        Button menu = new Button(this);
        menu.setText("MENU");
        menu.setOnClickListener(v -> menu());
        bts.addView(tentar);
        bts.addView(menu);
        telaErro.addView(bts);
        telaErro.setVisibility(View.GONE);
        raiz.addView(telaErro, new FrameLayout.LayoutParams(-1, -1));
    }

    private void mostrarErro(String msg) {
        erroNaCarga = true;
        txtErro.setText(msg);
        segundos = 15;
        txtContagem.setText("Tentando de novo em 15 segundos...");
        telaErro.setVisibility(View.VISIBLE);
        ui.removeCallbacks(relogio);
        ui.postDelayed(relogio, 1000);
    }

    private void menu() {
        String[] op = {"Recarregar a POS", "Trocar o código do ponto", "Testar a impressora", "Limpar cache e recarregar", "Sair do app"};
        new AlertDialog.Builder(this)
                .setTitle("Menu (ponto: " + ponto() + ")")
                .setItems(op, (d, i) -> {
                    if (i == 0) recarregar();
                    else if (i == 1) pedirPonto();
                    else if (i == 2) {
                        fila.execute(() -> {
                            String r = ImpressoraSunmi.teste();
                            ui.post(() -> new AlertDialog.Builder(this).setMessage(r == null ? "Teste enviado para a impressora." : r).setPositiveButton("OK", null).show());
                        });
                    } else if (i == 3) { if (web != null) web.clearCache(true); recarregar(); }
                    else finish();
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private class Cliente extends WebViewClient {
        @SuppressWarnings("deprecation")
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, String url) {
            Uri u = Uri.parse(url);
            return !HOST.equals(u.getHost()); // só o site do jogo abre aqui dentro
        }

        @Override
        public void onPageStarted(WebView v, String url, android.graphics.Bitmap f) { erroNaCarga = false; }

        @Override
        public void onPageFinished(WebView v, String url) {
            if (!erroNaCarga && telaErro != null) { telaErro.setVisibility(View.GONE); ui.removeCallbacks(relogio); }
            CookieManager.getInstance().flush();
        }

        @SuppressWarnings("deprecation")
        @Override
        public void onReceivedError(WebView v, int codigo, String desc, String url) {
            mostrarErro("Sem conexão com o servidor.\n(" + desc + ")");
        }

        @Override
        public void onReceivedSslError(WebView v, final SslErrorHandler h, SslError err) {
            String host = Uri.parse(err.getUrl() == null ? "" : err.getUrl()).getHost();
            byte[] cert = Confianca.bytesDoCertificado(err.getCertificate());
            if (!HOST.equals(host) || cert == null || err.getPrimaryError() != SslError.SSL_UNTRUSTED) {
                h.cancel();
                mostrarErro("Conexão não segura: o certificado do servidor não foi aceito.\n(Confira a data e a hora do aparelho.)");
                return;
            }
            final String digital = Confianca.sha256(cert);
            if (digital.equals(digitalAprovada)) { h.proceed(); return; }
            rede.execute(() -> {
                final boolean ok = Confianca.confere(getApplicationContext(), HOST, digital);
                ui.post(() -> {
                    if (ok) { digitalAprovada = digital; h.proceed(); }
                    else {
                        h.cancel();
                        mostrarErro("Conexão não segura: o certificado do servidor não foi aceito.\n(" + Confianca.ultimoErro + ")");
                    }
                });
            });
        }
    }

    private static String resposta(boolean ok, String code, String msg) {
        try {
            JSONObject o = new JSONObject();
            o.put("ok", ok); o.put("code", code); o.put("message", msg);
            return o.toString();
        } catch (Exception e) { return "{\"ok\":false}"; }
    }

    /** Mesmos nomes usados pela POS do site (pos.js): printTicket e printReading. */
    private class Ponte {
        @JavascriptInterface
        public String printTicket(String json) {
            final JSONObject t;
            try { t = new JSONObject(json); } catch (Exception e) { return resposta(false, "INVALID", "Cupom inválido."); }
            final String id = t.optString("printRequestId", String.valueOf(System.currentTimeMillis()));
            synchronized (jaImpressos) {
                if (jaImpressos.contains(id)) return resposta(false, "DUPLICATE_PRINT_REQUEST", "Já impresso.");
                jaImpressos.add(id);
            }
            if (!ImpressoraSunmi.pronta()) {
                synchronized (jaImpressos) { jaImpressos.remove(id); }
                return resposta(false, "NO_PRINTER", "Impressora da maquininha não encontrada.");
            }
            fila.execute(() -> {
                String r = ImpressoraSunmi.imprimirTicket(t);
                if (r != null) synchronized (jaImpressos) { jaImpressos.remove(id); }
            });
            return resposta(true, "QUEUED", "Enviado para a impressora.");
        }

        @JavascriptInterface
        public String printReading(String json) {
            final JSONObject t;
            try { t = new JSONObject(json); } catch (Exception e) { return resposta(false, "INVALID", "Leitura inválida."); }
            if (!ImpressoraSunmi.pronta()) return resposta(false, "NO_PRINTER", "Impressora da maquininha não encontrada.");
            fila.execute(() -> ImpressoraSunmi.imprimirLeitura(t));
            return resposta(true, "QUEUED", "Enviado para a impressora.");
        }
    }

    @Override
    public void onBackPressed() {
        long agora = System.currentTimeMillis();
        toquesVoltar = (agora - ultimoVoltar < 1500) ? toquesVoltar + 1 : 1;
        ultimoVoltar = agora;
        if (toquesVoltar >= 5) { toquesVoltar = 0; menu(); }
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        rede.shutdown();
        fila.shutdown();
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
