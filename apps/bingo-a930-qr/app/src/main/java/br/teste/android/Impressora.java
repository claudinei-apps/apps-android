package br.teste.android;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;

import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Envia bytes para a impressora da A930 pelo Bluetooth (Bluetooth Printer da PAX). */
public final class Impressora {

    public static final class Resultado {
        public final boolean ok;
        public final String msg;
        public final String code;
        Resultado(boolean ok, String msg, String code) { this.ok = ok; this.msg = msg; this.code = code; }
    }

    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final ExecutorService trabalho = Executors.newCachedThreadPool();

    private Impressora() {}

    public static List<BluetoothDevice> pareadas() {
        List<BluetoothDevice> out = new ArrayList<>();
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null) return out;
            Set<BluetoothDevice> s = a.getBondedDevices();
            if (s != null) out.addAll(s);
        } catch (Throwable ignored) {}
        return out;
    }

    public static String nome(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n == null ? d.getAddress() : n;
        } catch (Throwable e) {
            return d.getAddress();
        }
    }

    private static boolean pareceImpressora(BluetoothDevice d) {
        String n = nome(d).toLowerCase();
        return n.contains("print") || n.contains("pax") || n.contains("inner") || n.contains("pos")
                || n.contains("impress") || n.contains("pt-") || n.contains("mpt");
    }

    private static BluetoothDevice escolher(Context ctx) throws Exception {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null) throw new Exception("esta POS nao tem Bluetooth");
        if (!a.isEnabled()) {
            try { a.enable(); } catch (Throwable ignored) {}
            for (int i = 0; i < 30 && !a.isEnabled(); i++) Thread.sleep(200);
            if (!a.isEnabled()) throw new Exception("ligue o Bluetooth da POS");
        }
        List<BluetoothDevice> lista = pareadas();
        String salvo = Prefs.bt(ctx);
        for (BluetoothDevice d : lista) if (d.getAddress().equalsIgnoreCase(salvo)) return d;
        for (BluetoothDevice d : lista) if (pareceImpressora(d)) return d;
        if (lista.size() == 1) return lista.get(0);
        throw new Exception(lista.isEmpty()
                ? "nenhuma impressora pareada. Toque em 'Abrir Bluetooth' e pareie a impressora da POS"
                : "escolha a impressora na lista acima");
    }

    private static BluetoothSocket conectar(BluetoothDevice d) throws Exception {
        try { BluetoothAdapter.getDefaultAdapter().cancelDiscovery(); } catch (Throwable ignored) {}
        Exception ultimo = null;
        try {
            BluetoothSocket s = d.createRfcommSocketToServiceRecord(SPP);
            s.connect();
            return s;
        } catch (Exception e) { ultimo = e; }
        try {
            BluetoothSocket s = d.createInsecureRfcommSocketToServiceRecord(SPP);
            s.connect();
            return s;
        } catch (Exception e) { ultimo = e; }
        try {
            Method m = d.getClass().getMethod("createRfcommSocket", int.class);
            BluetoothSocket s = (BluetoothSocket) m.invoke(d, 1);
            s.connect();
            return s;
        } catch (Exception e) { ultimo = e; }
        throw new Exception("nao conectou na impressora " + nome(d) + ": " + (ultimo == null ? "" : ultimo.getMessage()));
    }

    private static void escrever(OutputStream out, byte[] dados) throws Exception {
        for (int i = 0; i < dados.length; i += 256) {
            out.write(dados, i, Math.min(256, dados.length - i));
            out.flush();
            Thread.sleep(20);
        }
    }

    private static Resultado enviarAgora(Context ctx, byte[] dados) throws Exception {
        BluetoothDevice d = escolher(ctx);
        BluetoothSocket s = conectar(d);
        try {
            escrever(s.getOutputStream(), dados);
            Thread.sleep(Math.min(8000, 1500 + dados.length / 10));
        } finally {
            try { s.close(); } catch (Throwable ignored) {}
        }
        return new Resultado(true, "Enviado para " + nome(d) + ".", "PRINTED");
    }

    /** Envia e espera (no maximo 60 s). Chame fora da tela principal. */
    public static synchronized Resultado enviar(final Context ctx, final byte[] dados) {
        Future<Resultado> f = trabalho.submit(() -> enviarAgora(ctx, dados));
        try {
            return f.get(60, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            f.cancel(true);
            return new Resultado(false, "A impressora nao respondeu em 60 s.", "PRINTER_TIMEOUT");
        } catch (Throwable e) {
            Throwable c = e;
            while (c.getCause() != null && c.getCause() != c) c = c.getCause();
            return new Resultado(false, "Nao imprimiu: " + (c.getMessage() == null ? c.getClass().getSimpleName() : c.getMessage()), "PRINTER_UNAVAILABLE");
        }
    }
}
