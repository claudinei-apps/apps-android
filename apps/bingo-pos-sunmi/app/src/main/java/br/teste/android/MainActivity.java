package br.teste.android;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Bingo POS para maquininhas Sunmi com Android antigo (V1s-G, Android 6). */
public class MainActivity extends Activity {
    static final String HOST = "bingo.turfkeno.online";
    static final String HOST_2 = "bingo90.apostabrasil.online";
    private static final String URL_POS = "https://" + HOST + "/onlinegames/bingo-pix/pos.php";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService rede = Executors.newSingleThreadExecutor();
    private final ExecutorService fila = Executors.newSingleThreadExecutor();
    private final Set<String> jaImpressos = new HashSet<>();

    private FrameLayout raiz;
    private WebView web;
    private LinearLayout telaErro;
    private TextView txtErro, txtContagem, txtAviso;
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

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ImpressoraSunmi.ligar(this);
        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.rgb(10, 30, 110));
        setContentView(raiz);

        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setUserAgentString(ws.getUserAgentString() + " BingoPOS-Sunmi/" + versao());
        CookieManager.getInstance().setAcceptCookie(true);
        web.addJavascriptInterface(new Ponte(), "KenoPrinter");
        web.setWebViewClient(new Cliente());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    String msg = m.message() == null ? "" : m.message();
                    // aviso de estilo bloqueado pela política de segurança: inofensivo, não mostrar
                    if (msg.contains("Content Security Policy")) return true;
                    aviso("Erro na tela: " + msg + " (linha " + m.lineNumber() + ")");
                }
                return false;
            }
        });
        web.setDownloadListener((url, ua, cd, mime, len) -> abrirFora(Uri.parse(url)));
        raiz.addView(web, new FrameLayout.LayoutParams(-1, -1));

        txtAviso = new TextView(this);
        txtAviso.setBackgroundColor(Color.rgb(180, 0, 0));
        txtAviso.setTextColor(Color.WHITE);
        txtAviso.setTextSize(12);
        txtAviso.setPadding(dp(6), dp(4), dp(6), dp(4));
        txtAviso.setVisibility(View.GONE);
        txtAviso.setOnClickListener(v -> txtAviso.setVisibility(View.GONE));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2);
        lp.gravity = Gravity.BOTTOM;
        raiz.addView(txtAviso, lp);

        montarTelaErro();
        recarregar();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void aviso(String t) {
        ui.post(() -> { txtAviso.setText(t + "  (toque para fechar)"); txtAviso.setVisibility(View.VISIBLE); });
    }

    private String versao() {
        try {
            PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), 0);
            return p.versionName;
        } catch (Exception e) {
            return "1";
        }
    }

    private TextView texto(String t, int tam, int cor) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextSize(tam); v.setTextColor(cor); v.setGravity(Gravity.CENTER);
        v.setPadding(dp(8), dp(6), dp(8), dp(6));
        return v;
    }

    private void recarregar() {
        ui.removeCallbacks(relogio);
        if (telaErro != null) telaErro.setVisibility(View.GONE);
        String atual = web.getUrl();
        if (atual != null && ehNosso(Uri.parse(atual))) web.reload(); else web.loadUrl(URL_POS);
    }

    private void montarTelaErro() {
        telaErro = new LinearLayout(this);
        telaErro.setOrientation(LinearLayout.VERTICAL);
        telaErro.setGravity(Gravity.CENTER);
        telaErro.setBackgroundColor(Color.rgb(10, 30, 110));
        telaErro.setPadding(dp(20), dp(20), dp(20), dp(20));
        telaErro.setClickable(true);
        TextView t = texto("BINGO", 30, Color.YELLOW);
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
        String[] op = {
                "Recarregar a POS",
                "Escolher impressora (atual: " + SeletorImpressora.atualNome(this) + ")",
                "Testar a impressora",
                "Limpar cache e recarregar",
                "Sair do app"};
        new AlertDialog.Builder(this)
                .setTitle("Bingo POS Sunmi " + versao())
                .setItems(op, (d, i) -> {
                    if (i == 0) recarregar();
                    else if (i == 1) SeletorImpressora.mostrar(this);
                    else if (i == 2) {
                        fila.execute(() -> {
                            String r = ImpressoraSunmi.teste("https://" + HOST);
                            ui.post(() -> new AlertDialog.Builder(this)
                                    .setMessage(r == null ? "Teste enviado para a impressora." : r)
                                    .setPositiveButton("OK", null).show());
                        });
                    } else if (i == 3) { web.clearCache(true); recarregar(); }
                    else finish();
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private static boolean ehNosso(Uri u) {
        String h = u.getHost() == null ? "" : u.getHost();
        return HOST.equals(h) || HOST_2.equals(h);
    }

    private boolean abrirFora(Uri u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
        return true;
    }

    private class Cliente extends WebViewClient {
        @SuppressWarnings("deprecation")
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, String url) {
            Uri u = Uri.parse(url);
            String path = u.getPath() == null ? "" : u.getPath();
            if (ehNosso(u) && !path.endsWith(".apk")) return false;
            return abrirFora(u);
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
            final String host = Uri.parse(err.getUrl() == null ? "" : err.getUrl()).getHost();
            byte[] cert = Confianca.bytesDoCertificado(err.getCertificate());
            boolean nosso = HOST.equals(host) || HOST_2.equals(host);
            if (!nosso || cert == null || err.getPrimaryError() != SslError.SSL_UNTRUSTED) {
                h.cancel();
                mostrarErro("Conexão não segura: o certificado do servidor não foi aceito.\n(Confira a data e a hora do aparelho.)");
                return;
            }
            final String digital = Confianca.sha256(cert);
            if (digital.equals(digitalAprovada)) { h.proceed(); return; }
            rede.execute(() -> {
                final boolean ok = Confianca.confere(getApplicationContext(), host, digital);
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

    private void evento(String requestId, String status, String message, String code) {
        try {
            JSONObject o = new JSONObject();
            o.put("printRequestId", requestId);
            o.put("status", status);
            o.put("message", message);
            o.put("code", code);
            final String js = "window.onKenoPrintEvent&&window.onKenoPrintEvent(" + o + ")";
            ui.post(() -> { if (web != null) web.evaluateJavascript(js, null); });
        } catch (Exception ignored) {
        }
    }

    private static String resposta(boolean ok, String code, String msg) {
        try {
            JSONObject o = new JSONObject();
            o.put("ok", ok); o.put("code", code); o.put("message", msg);
            return o.toString();
        } catch (Exception e) { return "{\"ok\":false}"; }
    }

    /** Mesmos nomes da ponte usada pelo painel da POS do Bingo (pos-ui.js). */
    private class Ponte {
        @JavascriptInterface
        public String getBingoReceiptVersion() { return "2"; }

        @JavascriptInterface
        public String getBingoAppVersion() { return versao() + " Sunmi"; }

        @JavascriptInterface
        public String printTicket(String json) {
            final JSONObject t;
            try { t = new JSONObject(json); } catch (Exception e) { return resposta(false, "INVALID", "Comprovante inválido."); }
            final String id = t.optString("printRequestId", String.valueOf(System.currentTimeMillis()));
            synchronized (jaImpressos) {
                if (jaImpressos.contains(id)) return resposta(false, "DUPLICATE_PRINT_REQUEST", "Este comprovante já foi enviado à impressora.");
                jaImpressos.add(id);
            }
            evento(id, "queued", "Na fila da impressora...", "QUEUED");
            fila.execute(() -> {
                evento(id, "printing", "Imprimindo...", "PRINTING");
                String r;
                try {
                    r = ImpressoraSunmi.imprimirTicket(MainActivity.this, t);
                } catch (Throwable e) {
                    r = "Erro ao montar o comprovante: " + e.getMessage();
                }
                if (r != null) synchronized (jaImpressos) { jaImpressos.remove(id); }
                evento(id, r == null ? "printed" : "failed", r == null ? "Comprovante impresso." : r, r == null ? "PRINTED" : "PRINTER");
            });
            return resposta(true, "QUEUED", "Impressão enviada à fila da POS.");
        }

        @JavascriptInterface
        public void openPrinterManager() { ui.post(MainActivity.this::menu); }

        @JavascriptInterface
        public String reloadWithoutCache() {
            ui.post(() -> { web.clearCache(true); web.reload(); });
            return resposta(true, "RELOAD", "Atualizando...");
        }
    }

    @Override
    public void onBackPressed() {
        if (telaErro != null && telaErro.getVisibility() == View.VISIBLE) { menu(); return; }
        if (web != null && web.canGoBack()) web.goBack(); else menu();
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
