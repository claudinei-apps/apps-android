package br.teste.android;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keno Real TV para TV box antiga. Abre o login/tela da TV do Keno.
 * Menu escondido: 5 toques no canto superior esquerdo, ou voltar 5 vezes, ou tecla MENU.
 */
public class MainActivity extends Activity {
    private static final String HOST = "kenoroyal.turfkeno.online";
    private static final String URL_INICIAL = "https://" + HOST + "/login.php";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService rede = Executors.newSingleThreadExecutor();

    private FrameLayout raiz;
    private WebView web;
    private TextView txtErro;
    private boolean erroNaCarga;
    private String digitalAprovada = "";
    private int toquesCanto, toquesVoltar;
    private long ultimoCanto, ultimoVoltar;

    private final Runnable tentarDeNovo = new Runnable() {
        @Override public void run() { recarregar(); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Color.BLACK);
        setContentView(raiz);
        modoTelaCheia();
        try {
            abrirTv();
        } catch (Throwable e) {
            TextView t = new TextView(this);
            t.setTextColor(Color.WHITE);
            t.setTextSize(20);
            t.setGravity(Gravity.CENTER);
            t.setText("Não foi possível abrir o navegador interno deste aparelho.\nAtualize o 'Android System WebView' na Play Store.\n\n" + e);
            raiz.removeAllViews();
            raiz.addView(t, new FrameLayout.LayoutParams(-1, -1));
        }
    }

    @Override
    public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) modoTelaCheia();
    }

    @SuppressWarnings("deprecation")
    private void modoTelaCheia() {
        try {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } catch (Exception ignored) {
        }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    private void abrirTv() {
        raiz.removeAllViews();
        web = new WebView(this);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setUserAgentString(ws.getUserAgentString() + " KenoTV/1");
        CookieManager.getInstance().setAcceptCookie(true);
        web.setBackgroundColor(Color.BLACK);
        web.setWebViewClient(new Cliente());
        web.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN && e.getX() < dp(60) && e.getY() < dp(60)) {
                    long agora = System.currentTimeMillis();
                    toquesCanto = (agora - ultimoCanto < 1500) ? toquesCanto + 1 : 1;
                    ultimoCanto = agora;
                    if (toquesCanto >= 5) { toquesCanto = 0; menu(); }
                }
                return false;
            }
        });
        raiz.addView(web, new FrameLayout.LayoutParams(-1, -1));
        txtErro = new TextView(this);
        txtErro.setTextColor(Color.WHITE);
        txtErro.setBackgroundColor(Color.rgb(10, 30, 110));
        txtErro.setTextSize(20);
        txtErro.setGravity(Gravity.CENTER);
        txtErro.setPadding(dp(20), dp(20), dp(20), dp(20));
        txtErro.setVisibility(View.GONE);
        raiz.addView(txtErro, new FrameLayout.LayoutParams(-1, -1));
        recarregar();
    }

    private void recarregar() {
        ui.removeCallbacks(tentarDeNovo);
        if (txtErro != null) txtErro.setVisibility(View.GONE);
        if (web != null) web.loadUrl(URL_INICIAL);
    }

    private void mostrarErro(String msg) {
        if (txtErro == null) return;
        erroNaCarga = true;
        txtErro.setText("KENO REAL TV\n\n" + msg + "\n\nTentando de novo em 15 segundos...");
        txtErro.setVisibility(View.VISIBLE);
        ui.removeCallbacks(tentarDeNovo);
        ui.postDelayed(tentarDeNovo, 15000);
    }

    private void menu() {
        String[] op = {"Recarregar a TV", "Limpar cache e recarregar", "Sair do app"};
        new AlertDialog.Builder(this)
                .setTitle("Menu Keno TV")
                .setItems(op, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int i) {
                        if (i == 0) recarregar();
                        else if (i == 1) { if (web != null) web.clearCache(true); recarregar(); }
                        else finish();
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private class Cliente extends WebViewClient {
        @SuppressWarnings("deprecation")
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, String url) {
            return !HOST.equals(Uri.parse(url).getHost());
        }

        @Override
        public void onPageStarted(WebView v, String url, android.graphics.Bitmap f) { erroNaCarga = false; }

        @Override
        public void onPageFinished(final WebView v, String url) {
            if (!erroNaCarga && txtErro != null) { txtErro.setVisibility(View.GONE); ui.removeCallbacks(tentarDeNovo); }
            CookieManager.getInstance().flush();
            ui.postDelayed(new Runnable() {
                @Override public void run() {
                    try {
                        if (web != null) web.evaluateJavascript("var b=document.getElementById('activateTv');if(b&&!(document.getElementById('activation')||{classList:{contains:function(){return true}}}).classList.contains('hidden')){b.click();}", null);
                    } catch (Exception ignored) {
                    }
                }
            }, 1500);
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
            rede.execute(new Runnable() {
                @Override public void run() {
                    final boolean ok = Confianca.confere(getApplicationContext(), HOST, digital);
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (ok) { digitalAprovada = digital; h.proceed(); }
                            else {
                                h.cancel();
                                mostrarErro("Conexão não segura: o certificado do servidor não foi aceito.\n(" + Confianca.ultimoErro + ")");
                            }
                        }
                    });
                }
            });
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent ev) {
        if (keyCode == KeyEvent.KEYCODE_MENU) { menu(); return true; }
        return super.onKeyDown(keyCode, ev);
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
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
