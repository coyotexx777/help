package com.ajudadamae;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Tela cheia, com letras gigantes e voz, que aparece no celular da mãe. */
public class AlertaActivity extends Activity {

    public static final String TIPO_MENSAGEM = "msg";
    public static final String TIPO_SEM_INTERNET = "sem_internet";
    public static final String TIPO_VOLTOU = "voltou";
    public static final String TIPO_LIBERAR = "liberar";
    public static final String TIPO_REINICIOU = "reiniciou";
    public static final String TIPO_BATERIA = "bateria";

    private static final int ID_NOTIF = 50;

    public static volatile boolean aberta = false;
    public static volatile String tipoAtual = null;

    private TextToSpeech tts;
    private boolean ttsPronto = false;
    private String falaPendente = null;
    private String falaAtual = null;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** Mostra o alerta (por cima de tudo) e deixa uma notificação de reserva. */
    public static void mostrar(Context c, String tipo, String texto) {
        Intent i = new Intent(c, AlertaActivity.class);
        i.putExtra("tipo", tipo);
        if (texto != null) i.putExtra("texto", texto);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try { c.startActivity(i); } catch (Exception ignored) { }

        // Reserva: se o Android não deixar abrir a tela sozinha, a notificação abre.
        PendingIntent pi = PendingIntent.getActivity(c, 3, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, Cfg.CANAL_ALERTA)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(titulo(tipo))
                .setContentText(texto != null ? texto : "Toque aqui")
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .build();
        NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
        try { if (nm != null) nm.notify(ID_NOTIF, n); } catch (Exception ignored) { }
    }

    private static String titulo(String tipo) {
        if (TIPO_MENSAGEM.equals(tipo)) return "💬 Mensagem do seu filho";
        if (TIPO_SEM_INTERNET.equals(tipo)) return "📵 Você está sem internet";
        if (TIPO_VOLTOU.equals(tipo)) return "✅ A internet voltou!";
        if (TIPO_LIBERAR.equals(tipo)) return "🛠️ Seu filho quer te ajudar";
        if (TIPO_REINICIOU.equals(tipo)) return "🔄 Seu celular reiniciou";
        if (TIPO_BATERIA.equals(tipo)) return "🪫 Sua bateria está acabando";
        return "Help!";
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("pt", "BR"));
                tts.setSpeechRate(0.9f);
                tts.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build());
                ttsPronto = true;
                if (falaPendente != null) {
                    falar(falaPendente);
                    falaPendente = null;
                }
            }
        });
        montar(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        montar(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        aberta = true;
    }

    @Override
    protected void onPause() {
        super.onPause();
        aberta = false;
    }

    private void montar(Intent intent) {
        handler.removeCallbacksAndMessages(null);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(ID_NOTIF);

        String tipo = intent.getStringExtra("tipo");
        final String texto = intent.getStringExtra("texto");
        tipoAtual = tipo;
        String tel = Cfg.p(this).getString("telFilho", "");

        int cor;
        String corpo;
        String fala;
        if (TIPO_MENSAGEM.equals(tipo)) {
            cor = Ui.AZUL;
            corpo = texto;
            fala = "Mensagem do seu filho. " + texto;
        } else if (TIPO_SEM_INTERNET.equals(tipo)) {
            cor = Ui.VERMELHO;
            corpo = "Toque no botão verde abaixo e ligue os DADOS MÓVEIS ou o WI-FI.\n\n"
                    + "Se você está num lugar sem sinal, é normal. Pode fechar.";
            fala = "Você está sem internet. Toque no botão verde, arrumar a internet, e ligue os dados móveis.";
        } else if (TIPO_VOLTOU.equals(tipo)) {
            cor = Ui.VERDE;
            corpo = "Pode continuar usando o celular normalmente.";
            fala = "A internet voltou.";
        } else if (TIPO_LIBERAR.equals(tipo) || TIPO_REINICIOU.equals(tipo)) {
            cor = Ui.ROXO;
            corpo = "1. Toque no botão verde abaixo.\n\n"
                    + "2. Se aparecer uma pergunta, toque em INICIAR AGORA.\n\n"
                    + "3. Se aparecer o botão INICIAR SERVIÇO, toque nele também.\n\n"
                    + "Depois é só esperar.";
            fala = (TIPO_REINICIOU.equals(tipo) ? "Seu celular reiniciou. " : "Seu filho quer te ajudar no celular. ")
                    + "Toque no botão verde. Se aparecer uma pergunta, toque em iniciar agora.";
        } else if (TIPO_BATERIA.equals(tipo)) {
            cor = Ui.LARANJA;
            corpo = "Coloque o celular para carregar, por favor.";
            fala = "Sua bateria está acabando. Coloque o celular para carregar.";
        } else {
            finish();
            return;
        }

        LinearLayout col = Ui.tela(this, cor);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView t = Ui.add(col, Ui.texto(this, titulo(tipo), 32, Color.WHITE, true), 20);
        t.setGravity(Gravity.CENTER);
        TextView c = Ui.add(col, Ui.texto(this, corpo, TIPO_MENSAGEM.equals(tipo) ? 34 : 26,
                Color.WHITE, TIPO_MENSAGEM.equals(tipo)), 28);
        c.setGravity(Gravity.CENTER);

        if (TIPO_MENSAGEM.equals(tipo)) {
            Ui.botao(col, "✅  ENTENDI", Ui.VERDE, 28, v -> {
                String resumo = texto.length() > 60 ? texto.substring(0, 60) + "…" : texto;
                Ntfy.enviar(Cfg.topicoFilho(this), "✓ A mãe viu sua mensagem", resumo, 2, null, null);
                finish();
            });
            Ui.botao(col, "🔊  OUVIR DE NOVO", Ui.CINZA, 24, v -> falar(falaAtual));
        } else if (TIPO_SEM_INTERNET.equals(tipo)) {
            Ui.botao(col, "📶  ARRUMAR A INTERNET", Ui.VERDE, 28, v -> Cfg.abrirPainelInternet(this));
        } else if (TIPO_LIBERAR.equals(tipo) || TIPO_REINICIOU.equals(tipo)) {
            Ui.botao(col, "👉  DEIXAR MEU FILHO AJUDAR", Ui.VERDE, 28, v -> {
                Cfg.p(this).edit().remove("liberarPendente").apply();
                Ntfy.enviar(Cfg.topicoFilho(this), "👉 A mãe tocou em \"Deixar meu filho ajudar\"",
                        "Tente conectar pelo RustDesk agora.", 4, null, null);
                Cfg.abrirRustdesk(this);
                finish();
            });
        } else {
            Ui.botao(col, "OK", Ui.VERDE, 28, v -> finish());
        }

        if (!tel.isEmpty() && !TIPO_VOLTOU.equals(tipo)) {
            Ui.botao(col, "📞  LIGAR PARA MEU FILHO", Ui.AZUL, 24, v -> Cfg.ligarPara(this, tel));
        }
        if (!TIPO_MENSAGEM.equals(tipo) && !precisaDoBotaoVerde(tipo)) {
            Ui.botao(col, "Fechar", Color.parseColor("#55000000"), 20, v -> finish());
        }

        falaAtual = fala;
        falar(fala);

        if (TIPO_VOLTOU.equals(tipo)) handler.postDelayed(this::finish, 7000);
    }

    private static boolean precisaDoBotaoVerde(String tipo) {
        return TIPO_LIBERAR.equals(tipo) || TIPO_REINICIOU.equals(tipo);
    }

    /** Na tela roxa, o botão "voltar" não fecha: ela precisa tocar no botão verde. */
    @Override
    public void onBackPressed() {
        if (precisaDoBotaoVerde(tipoAtual)) {
            falar(falaAtual);
            return;
        }
        super.onBackPressed();
    }

    private void falar(String s) {
        if (s == null) return;
        if (!ttsPronto) {
            falaPendente = s;
            return;
        }
        tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "fala");
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (tts != null) tts.shutdown();
        tipoAtual = null;
        super.onDestroy();
    }
}
