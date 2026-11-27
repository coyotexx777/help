package com.ajudadamae;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

/** Roda no celular do filho: recebe os avisos da mãe e avisa se o celular dela sumir. */
public class FilhoService extends Service {

    public static final String ACAO_TICK = "tick";
    private static final long INTERVALO = 15 * 60 * 1000L;
    private static final long SEM_SINAL = 45 * 60 * 1000L;

    private Ntfy.Escuta escuta;
    private Handler handler;
    private int idNotif = 100;

    public static void iniciar(Context c) {
        try { c.startForegroundService(new Intent(c, FilhoService.class)); } catch (Exception ignored) { }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        Cfg.criarCanais(this);
        ficarEmPrimeiroPlano();
        String topicos = Cfg.topicoFilho(this) + "," + Cfg.topicoStatus(this);
        escuta = new Ntfy.Escuta(topicos, Cfg.p(this).getString("ultimoIdFilho", null),
                (topico, titulo, msg, id, tempo) -> handler.post(() -> recebeu(topico, titulo, msg, tempo)),
                id -> Cfg.p(this).edit().putString("ultimoIdFilho", id).apply());
        escuta.start();
        agendarTick();
    }

    private void ficarEmPrimeiroPlano() {
        PendingIntent pi = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, Cfg.CANAL_FIXO)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("Help!")
                .setContentText("Recebendo os avisos do celular da mãe")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        ficarEmPrimeiroPlano();
        if (intent != null && ACAO_TICK.equals(intent.getAction())) tick();
        return START_STICKY;
    }

    private void recebeu(String topico, String titulo, String msg, long tempo) {
        SharedPreferences p = Cfg.p(this);
        if (topico != null && topico.endsWith("-status")) {
            long quando = tempo > 0 ? tempo : System.currentTimeMillis();
            if (quando >= p.getLong("ultimoSinal", 0)) {
                boolean estavaSumida = p.getBoolean("avisouSemSinal", false);
                p.edit().putString("status", msg).putLong("ultimoSinal", quando)
                        .putBoolean("avisouSemSinal", false).apply();
                if (estavaSumida) {
                    notificar("🟢 O celular da mãe voltou a dar sinal", "Já está conectado de novo.");
                }
            }
            return;
        }
        // Não mostra avisos muito antigos
        if (tempo > 0 && System.currentTimeMillis() - tempo > 12 * 60 * 60 * 1000L) return;
        notificar(titulo != null ? titulo : "Help!", msg);
    }

    private void notificar(String titulo, String texto) {
        PendingIntent pi = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(this, Cfg.CANAL_AVISOS)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setStyle(new Notification.BigTextStyle().bigText(texto))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        try { if (nm != null) nm.notify(idNotif++, n); } catch (Exception ignored) { }
    }

    private void agendarTick() {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = PendingIntent.getForegroundService(this, 3,
                new Intent(this, FilhoService.class).setAction(ACAO_TICK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + INTERVALO, pi);
    }

    private void tick() {
        agendarTick();
        SharedPreferences p = Cfg.p(this);
        long ultimo = p.getLong("ultimoSinal", 0);
        if (ultimo == 0 || p.getBoolean("avisouSemSinal", false)) return;
        // Só avisa se o SEU celular tem internet (senão o problema é aqui)
        if (!Cfg.temInternet(this)) return;
        if (System.currentTimeMillis() - ultimo > SEM_SINAL) {
            p.edit().putBoolean("avisouSemSinal", true).apply();
            notificar("⚠️ O celular da mãe não dá sinal " + Cfg.haQuantoTempo(ultimo),
                    "Pode estar sem internet, desligado ou sem bateria. Se for urgente, ligue para ela.");
        }
    }

    @Override
    public void onDestroy() {
        if (escuta != null) escuta.parar();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
