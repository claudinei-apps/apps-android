package br.teste.android;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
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
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/** Tela da impressora: procurar/escolher impressora e testes do QR. */
public class TesteActivity extends Activity {

    private LinearLayout raiz;
    private TextView status;
    private LinearLayout listaBt;
    private LinearLayout listaAchados;
    private final List<BluetoothDevice> achados = new ArrayList<>();
    private volatile boolean ocupado;
    private boolean querProcurar;

    private final BroadcastReceiver receptor = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(a)) {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d == null) return;
                for (BluetoothDevice x : achados) if (x.getAddress().equalsIgnoreCase(d.getAddress())) return;
                achados.add(d);
                montarAchados();
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)) {
                mostrar("Busca terminada: " + achados.size() + " aparelho(s) encontrado(s).");
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(a)) {
                montarListaBt();
                montarAchados();
            }
        }
    };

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

        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        registerReceiver(receptor, f);

        pedirPermissoes();

        texto("Impressora da maquininha", 20, true);
        status = texto("Pronto.", 15, true);
        status.setTextColor(Color.rgb(0, 90, 160));

        texto("1) Impressoras ja pareadas (toque para escolher)", 16, true);
        listaBt = new LinearLayout(this);
        listaBt.setOrientation(LinearLayout.VERTICAL);
        raiz.addView(listaBt);
        montarListaBt();

        texto("2) Procurar impressoras por perto", 16, true);
        botao("PROCURAR IMPRESSORAS", v -> procurar());
        listaAchados = new LinearLayout(this);
        listaAchados.setOrientation(LinearLayout.VERTICAL);
        raiz.addView(listaAchados);
        botao("Abrir Bluetooth do aparelho", v -> {
            try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); } catch (Exception ignored) {}
        });

        texto("3) Ligar o app de impressora da maquininha", 16, true);
        texto("Se der 'Connection refused', abra aqui o app de impressora, volte e teste de novo.", 13, false);
        botoesApps();

        texto("4) Testes", 16, true);
        botao("TESTAR CONEXAO (imprime 'CONEXAO OK')", v -> enviar("CONEXAO", conexaoOk()));
        for (int i = 1; i <= TestesA930.TOTAL; i++) {
            final int t = i;
            String nome = "TESTE " + t + " - " + TestesA930.nome(t) + (t >= 5 ? " (pode travar)" : "");
            botao(nome, v -> testar(t));
        }
        botao("8 - Imprimir pelo Android (servico de impressao)", v -> imprimirPeloAndroid());
        botao("9 - Enviar imagem do QR para outro app", v -> compartilhar());

        texto("Site", 16, true);
        final TextView site = texto(Prefs.host(this), 14, false);
        botao("Trocar endereco (principal / reserva)", v -> {
            String novo = Prefs.HOST_PRINCIPAL.equals(Prefs.host(this)) ? Prefs.HOST_RESERVA : Prefs.HOST_PRINCIPAL;
            Prefs.setHost(this, novo);
            site.setText(novo);
        });

        texto("Informacoes do aparelho", 16, true);
        texto(diagnostico(), 12, false);

        botao("Voltar para a POS", v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (listaBt != null) montarListaBt();
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(receptor); } catch (Throwable ignored) {}
        try { BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter(); if (a != null) a.cancelDiscovery(); } catch (Throwable ignored) {}
        super.onDestroy();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private TextView texto(String t, int sp, boolean negrito) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(sp);
        tv.setTextColor(Color.BLACK);
        if (negrito) tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setPadding(0, dp(8), 0, dp(4));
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

    private void mostrar(final String s) { runOnUiThread(() -> status.setText(s)); }

    // ---------- permissoes ----------

    private String[] permissoesNecessarias() {
        if (Build.VERSION.SDK_INT >= 31) {
            return new String[]{"android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT"};
        }
        return new String[]{"android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"};
    }

    private boolean temPermissoes() {
        if (Build.VERSION.SDK_INT < 23) return true;
        for (String p : permissoesNecessarias()) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    private void pedirPermissoes() {
        if (Build.VERSION.SDK_INT >= 23 && !temPermissoes()) requestPermissions(permissoesNecessarias(), 7);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        montarListaBt();
        if (querProcurar) {
            querProcurar = false;
            if (temPermissoes()) procurar();
            else mostrar("Sem permissao de localizacao/Bluetooth a busca nao funciona. Permita e toque em PROCURAR de novo.");
        }
    }

    // ---------- Bluetooth ----------

    private void montarListaBt() {
        listaBt.removeAllViews();
        List<BluetoothDevice> l = Impressora.pareadas();
        String salvo = Prefs.bt(this);
        if (l.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("Nenhum aparelho pareado. Use PROCURAR IMPRESSORAS.");
            listaBt.addView(tv);
            return;
        }
        for (final BluetoothDevice d : l) {
            Button b = new Button(this);
            b.setAllCaps(false);
            boolean marcado = d.getAddress().equalsIgnoreCase(salvo);
            b.setText((marcado ? "[X] " : "[ ] ") + Impressora.nome(d) + "  " + d.getAddress());
            b.setOnClickListener(v -> {
                Prefs.setBt(this, d.getAddress());
                montarListaBt();
                mostrar("Escolhida: " + Impressora.nome(d) + ". Toque em TESTAR CONEXAO.");
            });
            listaBt.addView(b);
        }
    }

    private void montarAchados() {
        runOnUiThread(() -> {
            listaAchados.removeAllViews();
            for (final BluetoothDevice d : achados) {
                Button b = new Button(this);
                b.setAllCaps(false);
                String est;
                try {
                    int s = d.getBondState();
                    est = s == BluetoothDevice.BOND_BONDED ? "pareado" : s == BluetoothDevice.BOND_BONDING ? "pareando..." : "toque para parear";
                } catch (Throwable e) {
                    est = "";
                }
                b.setText(Impressora.nome(d) + "  " + d.getAddress() + "  (" + est + ")");
                b.setOnClickListener(v -> escolherAchado(d));
                listaAchados.addView(b);
            }
        });
    }

    private void escolherAchado(BluetoothDevice d) {
        Prefs.setBt(this, d.getAddress());
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a != null) a.cancelDiscovery();
            if (d.getBondState() != BluetoothDevice.BOND_BONDED) {
                d.createBond();
                mostrar("Pareando com " + Impressora.nome(d) + "... Se pedir codigo, tente 0000 ou 1234.");
            } else {
                mostrar("Escolhida: " + Impressora.nome(d) + ". Toque em TESTAR CONEXAO.");
            }
        } catch (Throwable e) {
            mostrar("Nao consegui parear: " + e.getMessage());
        }
        montarListaBt();
    }

    private void procurar() {
        if (!temPermissoes()) {
            querProcurar = true;
            pedirPermissoes();
            return;
        }
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null) { mostrar("Esta maquininha nao tem Bluetooth."); return; }
            if (!a.isEnabled()) {
                try { a.enable(); } catch (Throwable ignored) {}
                mostrar("Ligando o Bluetooth... toque em PROCURAR de novo em alguns segundos.");
                return;
            }
            achados.clear();
            montarAchados();
            a.cancelDiscovery();
            boolean ok = a.startDiscovery();
            mostrar(ok ? "Procurando impressoras (uns 12 segundos)..." : "A busca nao iniciou. Ligue a Localizacao do aparelho e tente de novo.");
        } catch (Throwable e) {
            mostrar("Erro ao procurar: " + e.getMessage());
        }
    }

    // ---------- apps de impressora ----------

    private void botoesApps() {
        PackageManager pm = getPackageManager();
        int n = 0;
        try {
            for (PackageInfo pi : pm.getInstalledPackages(0)) {
                String p = pi.packageName.toLowerCase();
                if (!(p.contains("print") || p.contains("pax") || p.contains("pagseguro") || p.contains("pagbank"))) continue;
                if (p.equals(getPackageName())) continue;
                final Intent abrir = pm.getLaunchIntentForPackage(pi.packageName);
                if (abrir == null) continue;
                String rotulo;
                try { rotulo = String.valueOf(pi.applicationInfo.loadLabel(pm)); } catch (Throwable e) { rotulo = pi.packageName; }
                botao("Abrir " + rotulo + "  (" + pi.packageName + ")", v -> {
                    try { startActivity(abrir); } catch (Exception e) { mostrar("Nao abriu: " + e.getMessage()); }
                });
                n++;
            }
        } catch (Throwable ignored) {}
        if (n == 0) texto("Nenhum app de impressora com tela encontrado.", 13, false);
    }

    // ---------- testes ----------

    private byte[] conexaoOk() {
        String s = "\u001B@CONEXAO OK\n" + Prefs.bt(this) + "\n\n\n\n";
        return s.getBytes(Charset.forName("US-ASCII"));
    }

    private void testar(final int t) {
        try {
            enviar("TESTE " + t, TestesA930.montar(t));
        } catch (Exception e) {
            mostrar("TESTE " + t + " erro: " + e.getMessage());
        }
    }

    private void enviar(final String nome, final byte[] dados) {
        if (ocupado) { mostrar("Aguarde o envio anterior terminar..."); return; }
        ocupado = true;
        mostrar("Enviando " + nome + " (pode levar ate 20 s)...");
        final Context ctx = getApplicationContext();
        new Thread(() -> {
            try {
                Impressora.Resultado r = Impressora.enviar(ctx, dados);
                mostrar(nome + ": " + r.msg + (r.ok ? " Confira o papel." : ""));
            } catch (Throwable e) {
                mostrar(nome + " erro: " + e.getMessage());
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
            mostrar("Abriu a tela de impressao do Android. Veja se aparece a impressora da maquininha.");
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
        d.append("Apps de impressora/PAX/PagBank:\n");
        try {
            for (PackageInfo pi : getPackageManager().getInstalledPackages(0)) {
                String n = pi.packageName.toLowerCase();
                if (n.contains("pax") || n.contains("print") || n.contains("neptune") || n.contains("pagseguro") || n.contains("pagbank")) {
                    d.append("  ").append(pi.packageName).append(" ").append(pi.versionName).append('\n');
                }
            }
        } catch (Throwable e) {
            d.append("  (nao foi possivel listar)\n");
        }
        return d.toString();
    }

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
