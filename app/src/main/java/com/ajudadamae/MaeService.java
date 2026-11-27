package com.ajudadamae;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.CameraManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/**
 * Roda o tempo todo no celular da mãe:
 * recebe mensagens do filho, vigia a internet, bateria e câmera,
 * e manda sinais de vida para o celular do filho.
 */
public class MaeService extends Service {

    public static final String ACAO_TICK = "tick";
    public static final String EXTRA_BOOT = "boot";
    private static final long INTERVALO_SINAL = 15 * 60 * 1000L;
    private static final long ESPERA_SEM_INTERNET = 60 * 1000L;

    /** Lido pela tela da mãe para mostrar se a câmera está ligada. */
    public static volatile boolean cameraEmUso = false;

    private Ntfy.Escuta escuta;
    private Handler handler;
    private ConnectivityManager.NetworkCallback redeCallback;
    private CameraManager.AvailabilityCallback cameraCallback;
    private final Set<String> camerasOcupadas = new HashSet<>();
    private BroadcastReceiver bateriaReceiver;
    private BroadcastReceiver desbloqueioReceiver;
    private int bateria = -1;
    private boolean carregando = false;

    private final Runnable conferirInternet = () -> {
        if (!Cfg.temInternet(this)) ficouSemInternet();
    };

    private final Runnable avisarCameraLigada = () -> {
        if (cameraEmUso) enviarStatus();
    };

    public static void iniciar(Context c, boolean boot) {
        Intent i = new Intent(c, MaeService.class);
        i.putExtra(EXTRA_BOOT, boot);
        try { c.startForegroundService(i); } catch (Exception ignored) { }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        Cfg.criarCanais(this);
        ficarEmPrimeiroPlano();

        SharedPreferences p = Cfg.p(this);
        escuta = new Ntfy.Escuta(Cfg.topicoMae(this), p.getString("ultimoIdMae", null),
                (topico, titulo, msg, id, tempo) -> handler.post(() -> recebeu(msg, tempo)),
                id -> Cfg.p(this).edit().putString("ultimoIdMae", id).apply());
        escuta.start();

        vigiarInternet();
        vigiarBateria();
        vigiarCamera();
        vigiarDesbloqueio();
        agendarTick();
        if (pendente() != null) handler.postDelayed(lembrarLiberar, 60 * 1000L);
        handler.postDelayed(this::enviarStatus, 5000);
    }

    private void ficarEmPrimeiroPlano() {
        Intent abrir = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 1, abrir, PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, Cfg.CANAL_FIXO)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("Help! está ligado")
                .setContentText("Seu filho pode te ajudar quando precisar")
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
        if (intent != null) {
            if (ACAO_TICK.equals(intent.getAction())) {
                tick();
            } else if (intent.getBooleanExtra(EXTRA_BOOT, false)) {
                depoisDeReiniciar();
            }
        }
        return START_STICKY;
    }

    // ---------- Mensagens do filho ----------

    private void recebeu(String msg, long tempo) {
        if (msg == null) return;
        // Ignora mensagens muito antigas (ex.: de quando o celular ficou desligado por dias)
        if (tempo > 0 && System.currentTimeMillis() - tempo > 6 * 60 * 60 * 1000L) return;
        String m = msg.trim();
        if (m.startsWith(Cfg.CMD_STATUS)) {
            enviarStatus();
        } else if (m.startsWith(Cfg.CMD_RUSTDESK)) {
            marcarPendente(AlertaActivity.TIPO_LIBERAR);
            AlertaActivity.mostrar(this, AlertaActivity.TIPO_LIBERAR, null);
        } else if (!m.startsWith("#")) {
            AlertaActivity.mostrar(this, AlertaActivity.TIPO_MENSAGEM, m);
        }
    }

    // ---------- Internet ----------

    private void vigiarInternet() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return;
        redeCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    handler.post(() -> talvezVoltou());
                }
            }

            @Override
            public void onLost(Network network) {
                handler.removeCallbacks(conferirInternet);
                handler.postDelayed(conferirInternet, ESPERA_SEM_INTERNET);
            }
        };
        try { cm.registerDefaultNetworkCallback(redeCallback); } catch (Exception ignored) { }
    }

    /** Esse aviso do Android chega várias vezes; só age se antes estava sem internet. */
    private void talvezVoltou() {
        handler.removeCallbacks(conferirInternet);
        SharedPreferences p = Cfg.p(this);
        if (p.getLong("semInternetDesde", 0) > 0 || p.getBoolean("avisarReinicio", false)) {
            voltouInternet();
        }
    }

    private void ficouSemInternet() {
        SharedPreferences p = Cfg.p(this);
        if (p.getLong("semInternetDesde", 0) > 0) return; // já avisou
        p.edit().putLong("semInternetDesde", System.currentTimeMillis()).apply();
        AlertaActivity.mostrar(this, AlertaActivity.TIPO_SEM_INTERNET, null);
    }

    private void voltouInternet() {
        handler.removeCallbacks(conferirInternet);
        SharedPreferences p = Cfg.p(this);
        long desde = p.getLong("semInternetDesde", 0);
        if (desde > 0) {
            p.edit().putLong("semInternetDesde", 0).apply();
            long agora = System.currentTimeMillis();
            Ntfy.enviar(Cfg.topicoFilho(this), "🟢 Mãe voltou a ter internet",
                    "Ficou sem internet das " + Cfg.hora(desde) + " às " + Cfg.hora(agora) + ".",
                    3, "green_circle", null);
            if (AlertaActivity.aberta && AlertaActivity.TIPO_SEM_INTERNET.equals(AlertaActivity.tipoAtual)) {
                AlertaActivity.mostrar(this, AlertaActivity.TIPO_VOLTOU, null);
            }
        }
        if (p.getBoolean("avisarReinicio", false)) {
            p.edit().putBoolean("avisarReinicio", false).apply();
            Ntfy.enviar(Cfg.topicoFilho(this), "🔄 O celular da mãe reiniciou",
                    "Para controlar a tela, ela precisa tocar em \"Iniciar agora\". "
                            + "O app já mostrou essa instrução para ela.", 4, "arrows_counterclockwise", null);
        }
        enviarStatus();
    }

    // ---------- Reinício do celular ----------

    private void depoisDeReiniciar() {
        Cfg.p(this).edit().putBoolean("avisarReinicio", true).apply();
        marcarPendente(AlertaActivity.TIPO_REINICIOU);
        // Espera o celular terminar de ligar antes de mostrar a instrução
        handler.postDelayed(() -> AlertaActivity.mostrar(this, AlertaActivity.TIPO_REINICIOU, null), 20000);
        handler.postDelayed(() -> { if (Cfg.temInternet(this)) voltouInternet(); }, 30000);
    }

    // ---------- Tela roxa insistente ----------
    // Enquanto ela não tocar no botão verde, a tela roxa volta:
    // a cada 3 minutos e toda vez que ela desbloquear o celular.

    private void marcarPendente(String tipo) {
        Cfg.p(this).edit().putString("liberarPendente", tipo)
                .putLong("liberarDesde", System.currentTimeMillis()).apply();
        handler.removeCallbacks(lembrarLiberar);
        handler.postDelayed(lembrarLiberar, 3 * 60 * 1000L);
    }

    private String pendente() {
        SharedPreferences p = Cfg.p(this);
        String tipo = p.getString("liberarPendente", null);
        if (tipo == null) return null;
        long idade = System.currentTimeMillis() - p.getLong("liberarDesde", 0);
        long limite = AlertaActivity.TIPO_REINICIOU.equals(tipo) ? 12 * 60 * 60 * 1000L : 30 * 60 * 1000L;
        if (idade > limite) {
            p.edit().remove("liberarPendente").apply();
            return null;
        }
        return tipo;
    }

    private final Runnable lembrarLiberar = new Runnable() {
        @Override
        public void run() {
            String tipo = pendente();
            if (tipo == null) return;
            if (!(AlertaActivity.aberta && tipo.equals(AlertaActivity.tipoAtual))) {
                AlertaActivity.mostrar(MaeService.this, tipo, null);
            }
            handler.postDelayed(this, 3 * 60 * 1000L);
        }
    };

    private void vigiarDesbloqueio() {
        desbloqueioReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                String tipo = pendente();
                if (tipo != null) handler.postDelayed(
                        () -> AlertaActivity.mostrar(MaeService.this, tipo, null), 1500);
            }
        };
        registerReceiver(desbloqueioReceiver, new IntentFilter(Intent.ACTION_USER_PRESENT));
    }

    // ---------- Bateria ----------

    private void vigiarBateria() {
        bateriaReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                int nivel = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int escala = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                if (nivel < 0 || escala <= 0) return;
                bateria = nivel * 100 / escala;
                carregando = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL;
                conferirBateria();
            }
        };
        registerReceiver(bateriaReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    private void conferirBateria() {
        SharedPreferences p = Cfg.p(this);
        boolean avisou = p.getBoolean("avisouBateria", false);
        if (!carregando && bateria >= 0 && bateria <= 15 && !avisou) {
            p.edit().putBoolean("avisouBateria", true).apply();
            Ntfy.enviar(Cfg.topicoFilho(this), "🪫 Bateria da mãe em " + bateria + "%",
                    "Se acabar, você não vai conseguir acessar o celular dela.", 4, "battery", null);
            AlertaActivity.mostrar(this, AlertaActivity.TIPO_BATERIA, null);
        } else if ((carregando || bateria > 30) && avisou) {
            p.edit().putBoolean("avisouBateria", false).apply();
        }
    }

    // ---------- Câmera ----------

    private void vigiarCamera() {
        CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
        if (cm == null) return;
        cameraCallback = new CameraManager.AvailabilityCallback() {
            @Override
            public void onCameraAvailable(String id) {
                camerasOcupadas.remove(id);
                atualizarCamera();
            }

            @Override
            public void onCameraUnavailable(String id) {
                camerasOcupadas.add(id);
                atualizarCamera();
            }
        };
        try { cm.registerAvailabilityCallback(cameraCallback, handler); } catch (Exception ignored) { }
    }

    private void atualizarCamera() {
        boolean antes = cameraEmUso;
        cameraEmUso = !camerasOcupadas.isEmpty();
        if (antes != cameraEmUso) {
            handler.removeCallbacks(avisarCameraLigada);
            // Espera 5 s para não avisar quando a câmera liga só um instante (ex.: desbloqueio pelo rosto)
            if (cameraEmUso) handler.postDelayed(avisarCameraLigada, 5000);
            else enviarStatus();
        }
    }

    // ---------- Sinal de vida ----------

    private void agendarTick() {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(this, MaeService.class).setAction(ACAO_TICK);
        PendingIntent pi = PendingIntent.getForegroundService(this, 2, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + INTERVALO_SINAL, pi);
    }

    private void tick() {
        agendarTick();
        if (Cfg.temInternet(this)) {
            if (Cfg.p(this).getLong("semInternetDesde", 0) > 0) voltouInternet();
            else enviarStatus();
        } else {
            ficouSemInternet();
        }
    }

    private void enviarStatus() {
        try {
            JSONObject o = new JSONObject();
            o.put("b", bateria);
            o.put("c", carregando);
            o.put("n", Cfg.tipoInternet(this));
            o.put("cam", cameraEmUso);
            o.put("ov", Build.VERSION.SDK_INT >= 23 && Settings.canDrawOverlays(this));
            o.put("rd", Cfg.rustdeskInstalado(this));
            final String json = o.toString();
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            final PowerManager.WakeLock wl = pm == null ? null
                    : pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ajudamae:status");
            if (wl != null) wl.acquire(30000);
            Ntfy.enviar(Cfg.topicoStatus(this), null, json, 1, null, ok -> {
                if (wl != null && wl.isHeld()) wl.release();
            });
        } catch (Exception ignored) { }
    }

    @Override
    public void onDestroy() {
        if (escuta != null) escuta.parar();
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null && redeCallback != null) cm.unregisterNetworkCallback(redeCallback);
        } catch (Exception ignored) { }
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            if (cm != null && cameraCallback != null) cm.unregisterAvailabilityCallback(cameraCallback);
        } catch (Exception ignored) { }
        try { if (bateriaReceiver != null) unregisterReceiver(bateriaReceiver); } catch (Exception ignored) { }
        try { if (desbloqueioReceiver != null) unregisterReceiver(desbloqueioReceiver); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    /** Cancela notificações de alerta que ficaram para trás. */
    public static void limparAlertas(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(50);
    }
}
