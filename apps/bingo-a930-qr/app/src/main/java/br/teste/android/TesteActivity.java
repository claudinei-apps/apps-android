package br.teste.android;

import android.app.Activity;
import android.bluetooth.BluetoothDevice;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.print.pdf.PrintedPdfDocument;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

/** Tela de testes: cada botao tenta imprimir o QR de um jeito diferente. */
public class TesteActivity extends Activity {

    private LinearLayout raiz;
    private TextView status;
    private TextView escolha;
    private LinearLayout listaBt;
    private volatile boolean ocupado;

    private String urlTeste() {
        return Prefs.host(this) + "/onlinegames/login.php?qr=teste-a930-0000000000000000000000000000000000000";
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        int p = dp(12);
        raiz.setPadding(p, p, p, p);
        sv.addView(raiz);
        setContentView(sv);

        if (Build.VERSION.SDK_INT >= 31) {
            requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 1);
        }

        texto("Teste do QR Code - A930", 20, true);
        texto("Toque em cada TESTE (um de cada vez) e veja o papel. Quando um QR sair e o celular conseguir ler, toque em USAR daquele numero: as cartelas passam a sair com ele.", 14, false);
        status = texto("Pronto.", 15, true);
        status.setTextColor(Color.rgb(0, 90, 160));
        escolha = texto("", 15, true);
        atualizarEscolha();

        texto("Impressora (Bluetooth)", 17, true);
        listaBt = new LinearLayout(this);
        listaBt.setOrientation(LinearLayout.VERTICAL);
        raiz.addView(listaBt);
        montarListaBt();
        botao("Abrir Bluetooth do aparelho", v -> {
            try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); } catch (Exception ignored) {}
        });

        texto("Testes de QR", 17, true);
        for (int i = 1; i <= EscPos.METODOS; i++) linhaMetodo(i);
        botao("Usar SEM QR (so o link escrito)", v -> { Prefs.setMetodo(this, 0); atualizarEscolha(); });

        texto("Outros caminhos", 17, true);
        botao("8 - Imprimir pelo Android (servico de impressao)", v -> imprimirPeloAndroid());
        botao("9 - Enviar imagem do QR para outro app", v -> compartilhar());

        texto("Site", 17, true);
        final TextView site = texto(Prefs.host(this), 14, false);
        botao("Trocar endereco (principal / reserva)", v -> {
            String novo = Prefs.HOST_PRINCIPAL.equals(Prefs.host(this)) ? Prefs.HOST_RESERVA : Prefs.HOST_PRINCIPAL;
            Prefs.setHost(this, novo);
            site.setText(novo);
        });

        texto("Informacoes do aparelho (tire foto se pedirem)", 17, true);
        texto(diagnostico(), 12, false);

        botao("Voltar para a POS", v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (listaBt != null) montarListaBt();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private TextView texto(String t, int sp, boolean negrito) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(sp);
        tv.setTextColor(Color.BLACK);
        if (negrito) tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setPadding(0, dp(6), 0, dp(4));
        raiz.addView(tv);
        return tv;
    }

    private Button botao(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        raiz.addView(b);
        return b;
    }

    private void linhaMetodo(final int m) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        Button t = new Button(this);
        t.setAllCaps(false);
        t.setText("TESTE " + m + " - " + EscPos.nome(m));
        t.setOnClickListener(v -> testar(m));
        Button u = new Button(this);
        u.setAllCaps(false);
        u.setText("USAR " + m);
        u.setOnClickListener(v -> { Prefs.setMetodo(this, m); atualizarEscolha(); });
        l.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 3f));
        l.addView(u, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        raiz.addView(l);
    }

    private void atualizarEscolha() {
        int m = Prefs.metodo(this);
        escolha.setText("Cartelas saem com: " + (m == 0 ? "sem QR (so o link)" : m + " - " + EscPos.nome(m)));
    }

    private void montarListaBt() {
        listaBt.removeAllViews();
        List<BluetoothDevice> l = Impressora.pareadas();
        String salvo = Prefs.bt(this);
        if (l.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("Nenhum aparelho pareado. Toque em Abrir Bluetooth e pareie a impressora da POS.");
            listaBt.addView(tv);
            return;
        }
        for (final BluetoothDevice d : l) {
            Button b = new Button(this);
            b.setAllCaps(false);
            boolean marcado = d.getAddress().equalsIgnoreCase(salvo);
            b.setText((marcado ? "[X] " : "[ ] ") + Impressora.nome(d) + "  " + d.getAddress());
            b.setOnClickListener(v -> { Prefs.setBt(this, d.getAddress()); montarListaBt(); });
            listaBt.addView(b);
        }
    }

    private void mostrar(final String s) { runOnUiThread(() -> status.setText(s)); }

    private void testar(final int m) {
        if (ocupado) { mostrar("Aguarde o teste anterior terminar..."); return; }
        ocupado = true;
        mostrar("Enviando TESTE " + m + "...");
        final Context ctx = getApplicationContext();
        new Thread(() -> {
            try {
                Impressora.Resultado r = Impressora.enviar(ctx, EscPos.teste(m, urlTeste()));
                mostrar("TESTE " + m + ": " + r.msg + (r.ok ? " Confira o papel." : ""));
            } catch (Throwable e) {
                mostrar("TESTE " + m + " erro: " + e.getMessage());
            } finally {
                ocupado = false;
            }
        }).start();
    }

    private void imprimirPeloAndroid() {
        try {
            final Bitmap bmp = Qr.bitmap(urlTeste(), 8, 4);
            PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
            if (pm == null) { mostrar("Este aparelho nao tem servico de impressao do Android."); return; }
            pm.print("Teste QR A930", new AdaptadorBitmap(this, bmp),
                    new PrintAttributes.Builder().setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME).build());
            mostrar("Abriu a tela de impressao do Android. Veja se aparece a impressora da POS.");
        } catch (Throwable e) {
            mostrar("Impressao pelo Android falhou: " + e.getMessage());
        }
    }

    private void compartilhar() {
        try {
            Bitmap bmp = Qr.bitmap(urlTeste(), 8, 4);
            File f = new File(getCacheDir(), "qr-teste.png");
            try (FileOutputStream o = new FileOutputStream(f)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, o);
            }
            Uri u = Uri.parse("content://" + getPackageName() + ".arquivos/qr-teste.png");
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("image/png");
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.setClipData(ClipData.newRawUri("qr", u));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Enviar QR para..."));
            mostrar("Escolha o app da impressora na lista (se aparecer).");
        } catch (Throwable e) {
            mostrar("Nao consegui compartilhar: " + e.getMessage());
        }
    }

    private String diagnostico() {
        StringBuilder d = new StringBuilder();
        d.append("Aparelho: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" - Android ").append(Build.VERSION.RELEASE).append('\n');
        d.append("Bluetooth pareados:\n");
        for (BluetoothDevice b : Impressora.pareadas()) d.append("  ").append(Impressora.nome(b)).append('\n');
        d.append("Apps de impressora/PAX:\n");
        try {
            for (PackageInfo pi : getPackageManager().getInstalledPackages(0)) {
                String n = pi.packageName.toLowerCase();
                if (n.contains("pax") || n.contains("print") || n.contains("neptune") || n.contains("paydroid")) {
                    d.append("  ").append(pi.packageName).append(" ").append(pi.versionName).append('\n');
                }
            }
        } catch (Throwable e) {
            d.append("  (nao foi possivel listar)\n");
        }
        return d.toString();
    }

    /** Entrega o QR como PDF para o servico de impressao do Android. */
    private static class AdaptadorBitmap extends PrintDocumentAdapter {
        private final Context ctx;
        private final Bitmap bmp;
        private PrintAttributes attrs;

        AdaptadorBitmap(Context ctx, Bitmap bmp) { this.ctx = ctx; this.bmp = bmp; }

        @Override
        public void onLayout(PrintAttributes old, PrintAttributes novo, CancellationSignal cancel,
                             LayoutResultCallback cb, Bundle extras) {
            attrs = novo;
            if (cancel.isCanceled()) { cb.onLayoutCancelled(); return; }
            PrintDocumentInfo info = new PrintDocumentInfo.Builder("qr.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_PHOTO)
                    .setPageCount(1).build();
            cb.onLayoutFinished(info, true);
        }

        @Override
        public void onWrite(PageRange[] pages, ParcelFileDescriptor dest, CancellationSignal cancel,
                            WriteResultCallback cb) {
            PrintedPdfDocument pdf = new PrintedPdfDocument(ctx, attrs);
            try {
                PdfDocument.Page pg = pdf.startPage(0);
                Canvas c = pg.getCanvas();
                Rect area = pg.getInfo().getContentRect();
                int lado = Math.min(area.width(), area.height());
                Rect alvo = new Rect(area.left, area.top, area.left + lado, area.top + lado);
                Paint p = new Paint();
                p.setFilterBitmap(false);
                p.setAntiAlias(false);
                c.drawBitmap(bmp, null, alvo, p);
                pdf.finishPage(pg);
                try (FileOutputStream o = new FileOutputStream(dest.getFileDescriptor())) {
                    pdf.writeTo(o);
                }
                cb.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
            } catch (Exception e) {
                cb.onWriteFailed(e.toString());
            } finally {
                pdf.close();
            }
        }
    }
}
