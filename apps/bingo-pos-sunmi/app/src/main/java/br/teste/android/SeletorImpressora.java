package br.teste.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.Toast;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Escolha da impressora (interna Sunmi ou Bluetooth) e envio para a impressora Bluetooth. */
public final class SeletorImpressora {
    private SeletorImpressora() {}

    private static final String PREFS = "bingo_pos";
    public static final String SUNMI = "SUNMI";
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    public static String atualId(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("imp_id", SUNMI);
    }

    public static String atualNome(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("imp_nome", "Impressora interna da maquininha");
    }

    private static void salvar(Context c, String id, String nome) {
        SharedPreferences.Editor e = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        e.putString("imp_id", id).putString("imp_nome", nome).apply();
    }

    /** Envia os bytes para a impressora Bluetooth. null = ok, ou a mensagem de erro. */
    public static String enviarBluetooth(String mac, byte[] dados) {
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null) return "Este aparelho não tem Bluetooth.";
        if (!ad.isEnabled()) return "Bluetooth desligado. Ligue o Bluetooth da maquininha.";
        BluetoothSocket s = null;
        try {
            try { ad.cancelDiscovery(); } catch (Throwable ignored) {}
            BluetoothDevice d = ad.getRemoteDevice(mac);
            try {
                s = d.createRfcommSocketToServiceRecord(SPP);
                s.connect();
            } catch (Throwable e1) {
                try { if (s != null) s.close(); } catch (Throwable ignored) {}
                s = d.createInsecureRfcommSocketToServiceRecord(SPP);
                s.connect();
            }
            OutputStream o = s.getOutputStream();
            int pos = 0;
            while (pos < dados.length) {
                int n = Math.min(1024, dados.length - pos);
                o.write(dados, pos, n);
                pos += n;
                try { Thread.sleep(30); } catch (InterruptedException ignored) {}
            }
            o.flush();
            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
            return null;
        } catch (SecurityException e) {
            return "Sem permissão de Bluetooth. Abra o menu > Escolher impressora e permita.";
        } catch (Throwable e) {
            return "Não conectou na impressora Bluetooth (ligada e perto?): " + e.getMessage();
        } finally {
            if (s != null) try { s.close(); } catch (Throwable ignored) {}
        }
    }

    private static String[] permissoesFaltando(Activity a) {
        List<String> l = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            if (a.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != PackageManager.PERMISSION_GRANTED) l.add("android.permission.BLUETOOTH_CONNECT");
            if (a.checkSelfPermission("android.permission.BLUETOOTH_SCAN") != PackageManager.PERMISSION_GRANTED) l.add("android.permission.BLUETOOTH_SCAN");
        } else if (Build.VERSION.SDK_INT >= 23) {
            if (a.checkSelfPermission("android.permission.ACCESS_COARSE_LOCATION") != PackageManager.PERMISSION_GRANTED) l.add("android.permission.ACCESS_COARSE_LOCATION");
        }
        return l.toArray(new String[0]);
    }

    private static String nomeDe(BluetoothDevice d) {
        String n = null;
        try { n = d.getName(); } catch (Throwable ignored) {}
        return (n == null || n.isEmpty()) ? "Dispositivo" : n;
    }

    /** Tela para procurar e escolher a impressora. */
    public static void mostrar(final Activity a) {
        final BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        final String[] falta = permissoesFaltando(a);
        if (falta.length > 0) {
            a.requestPermissions(falta, 77);
            Toast.makeText(a, "Permita o acesso e abra \"Escolher impressora\" de novo.", Toast.LENGTH_LONG).show();
            return;
        }

        final List<String> ids = new ArrayList<>();
        final List<String> textos = new ArrayList<>();
        final Map<String, BluetoothDevice> achados = new LinkedHashMap<>();
        final ArrayAdapter<String> adp = new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, textos);
        final ListView lista = new ListView(a);
        lista.setAdapter(adp);
        final String atual = atualId(a);

        final Runnable[] montar = new Runnable[1];
        montar[0] = new Runnable() {
            @Override public void run() {
                ids.clear(); textos.clear();
                ids.add(SUNMI);
                textos.add((SUNMI.equals(atual) ? "✔ " : "") + "Impressora interna da maquininha");
                if (ad != null) {
                    try {
                        Set<BluetoothDevice> pareados = ad.getBondedDevices();
                        if (pareados != null) for (BluetoothDevice d : pareados) {
                            String id = "BT:" + d.getAddress();
                            ids.add(id);
                            textos.add((id.equals(atual) ? "✔ " : "") + nomeDe(d) + "\n" + d.getAddress() + " (pareada)");
                        }
                    } catch (Throwable ignored) {}
                    for (BluetoothDevice d : achados.values()) {
                        String id = "BT:" + d.getAddress();
                        if (ids.contains(id)) continue;
                        ids.add(id);
                        textos.add(nomeDe(d) + "\n" + d.getAddress() + " (nova - toque para parear)");
                    }
                }
                adp.notifyDataSetChanged();
            }
        };
        montar[0].run();

        final AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle("Escolher impressora")
                .setView(lista)
                .setNeutralButton("Procurar", null)
                .setNegativeButton("Fechar", null)
                .create();

        final BroadcastReceiver rx = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                String ac = i.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(ac)) {
                    BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (d != null) { achados.put(d.getAddress(), d); montar[0].run(); }
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(ac)) {
                    Button b = dlg.getButton(DialogInterface.BUTTON_NEUTRAL);
                    if (b != null) b.setText("Procurar");
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        a.registerReceiver(rx, f);

        lista.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                String escolhido = ids.get(pos);
                if (SUNMI.equals(escolhido)) {
                    salvar(a, SUNMI, "Impressora interna da maquininha");
                    Toast.makeText(a, "Impressora escolhida: interna da maquininha", Toast.LENGTH_LONG).show();
                    dlg.dismiss();
                    return;
                }
                String mac = escolhido.substring(3);
                BluetoothDevice d = achados.get(mac);
                try {
                    if (d == null && ad != null) d = ad.getRemoteDevice(mac);
                    if (d != null && d.getBondState() == BluetoothDevice.BOND_NONE) {
                        try { ad.cancelDiscovery(); } catch (Throwable ignored) {}
                        d.createBond();
                        Toast.makeText(a, "Confirme o pareamento (senha comum: 0000 ou 1234) e escolha de novo.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    salvar(a, escolhido, d == null ? mac : nomeDe(d));
                    Toast.makeText(a, "Impressora escolhida: " + (d == null ? mac : nomeDe(d)), Toast.LENGTH_LONG).show();
                    dlg.dismiss();
                } catch (Throwable e) {
                    Toast.makeText(a, "Não foi possível escolher: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        });

        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                try { if (ad != null) ad.cancelDiscovery(); } catch (Throwable ignored) {}
                try { a.unregisterReceiver(rx); } catch (Throwable ignored) {}
            }
        });
        dlg.show();

        dlg.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (ad == null) { Toast.makeText(a, "Este aparelho não tem Bluetooth.", Toast.LENGTH_LONG).show(); return; }
                try {
                    if (!ad.isEnabled()) { Toast.makeText(a, "Ligue o Bluetooth da maquininha primeiro.", Toast.LENGTH_LONG).show(); return; }
                    achados.clear();
                    montar[0].run();
                    if (ad.isDiscovering()) ad.cancelDiscovery();
                    ad.startDiscovery();
                    ((Button) v).setText("Procurando...");
                } catch (Throwable e) {
                    Toast.makeText(a, "Erro ao procurar: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        });
    }
}
