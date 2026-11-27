package com.ajudadamae;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Configurações salvas e funções usadas pelos dois modos (mãe e filho). */
public class Cfg {

    public static final String RUSTDESK = "com.carriez.flutter_hbb";

    public static final String CANAL_FIXO = "fixo";
    public static final String CANAL_AVISOS = "avisos";
    public static final String CANAL_ALERTA = "alerta";

    // Comandos que o filho manda para o celular da mãe
    public static final String CMD_STATUS = "#status";
    public static final String CMD_RUSTDESK = "#rustdesk";

    public static SharedPreferences p(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    public static String papel(Context c) { return p(c).getString("papel", null); }
    public static String codigo(Context c) { return p(c).getString("codigo", ""); }

    public static String topicoMae(Context c) { return "ajudamae-" + codigo(c) + "-mae"; }
    public static String topicoFilho(Context c) { return "ajudamae-" + codigo(c) + "-filho"; }
    public static String topicoStatus(Context c) { return "ajudamae-" + codigo(c) + "-status"; }

    /** Código de pareamento: 10 letras/números fáceis de ler (sem 0/O, 1/I/L). */
    public static String gerarCodigo() {
        String alfabeto = "abcdefghjkmnpqrstuvwxyz23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append(alfabeto.charAt(r.nextInt(alfabeto.length())));
        return sb.toString();
    }

    public static String limparCodigo(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    public static String codigoBonito(String c) {
        String u = c.toUpperCase(Locale.ROOT);
        if (u.length() == 10) return u.substring(0, 5) + "-" + u.substring(5);
        return u;
    }

    public static String hora(long ms) {
        return new SimpleDateFormat("HH:mm", new Locale("pt", "BR")).format(new Date(ms));
    }

    public static String haQuantoTempo(long ms) {
        long min = (System.currentTimeMillis() - ms) / 60000;
        if (min < 1) return "agora mesmo";
        if (min < 60) return "há " + min + " min";
        long h = min / 60;
        if (h < 24) return "há " + h + " h " + (min % 60) + " min";
        return "há " + (h / 24) + " dia(s)";
    }

    // ---------- Internet ----------

    public static boolean temInternet(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network n = cm.getActiveNetwork();
        if (n == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(n);
        return caps != null
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    public static String tipoInternet(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return "nenhuma";
        Network n = cm.getActiveNetwork();
        if (n == null) return "nenhuma";
        NetworkCapabilities caps = cm.getNetworkCapabilities(n);
        if (caps == null) return "nenhuma";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "wifi";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "dados";
        return "outra";
    }

    /** Abre o painel do Android com Wi-Fi e Dados móveis. */
    public static void abrirPainelInternet(Context c) {
        Intent i;
        if (Build.VERSION.SDK_INT >= 29) i = new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY);
        else i = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (Exception e) {
            Intent j = new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { c.startActivity(j); } catch (Exception ignored) { }
        }
    }

    // ---------- RustDesk ----------

    public static boolean rustdeskInstalado(Context c) {
        try {
            c.getPackageManager().getPackageInfo(RUSTDESK, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static void abrirRustdesk(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(RUSTDESK);
        if (i == null) {
            abrirPlayStore(c);
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (Exception ignored) { }
    }

    public static void abrirPlayStore(Context c) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + RUSTDESK));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (Exception e) {
            Intent w = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=" + RUSTDESK));
            w.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { c.startActivity(w); } catch (Exception ignored) { }
        }
    }

    public static void ligarPara(Context c, String numero) {
        if (numero == null || numero.trim().isEmpty()) return;
        Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + numero.trim()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (Exception ignored) { }
    }

    public static void copiar(Context c, String texto) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("texto", texto));
    }

    // ---------- Notificações ----------

    public static void criarCanais(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel fixo = new NotificationChannel(CANAL_FIXO, "Funcionando em segundo plano",
                NotificationManager.IMPORTANCE_MIN);
        fixo.setShowBadge(false);
        nm.createNotificationChannel(fixo);

        NotificationChannel avisos = new NotificationChannel(CANAL_AVISOS, "Avisos",
                NotificationManager.IMPORTANCE_HIGH);
        avisos.enableVibration(true);
        nm.createNotificationChannel(avisos);

        NotificationChannel alerta = new NotificationChannel(CANAL_ALERTA, "Alertas em tela cheia",
                NotificationManager.IMPORTANCE_HIGH);
        alerta.enableVibration(true);
        nm.createNotificationChannel(alerta);
    }
}
