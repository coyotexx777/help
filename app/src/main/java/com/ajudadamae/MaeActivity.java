package com.ajudadamae;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Tela do celular da mãe: configuração (feita pelo filho) e tela simples do dia a dia. */
public class MaeActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean modoConfig = false;
    private TextView caixaInternet;
    private TextView caixaResposta;

    private final Runnable atualizar = new Runnable() {
        @Override
        public void run() {
            atualizarInternet();
            handler.postDelayed(this, 3000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Cfg.criarCanais(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        montar();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(atualizar);
    }

    private void montar() {
        handler.removeCallbacks(atualizar);
        if (Cfg.codigo(this).isEmpty()) {
            montarCodigo();
        } else if (modoConfig || !essenciaisProntos()) {
            MaeService.iniciar(this, false);
            montarChecklist();
        } else {
            MaeService.iniciar(this, false);
            montarInicio();
        }
    }

    // ---------- Passo 1: código e telefone ----------

    private void montarCodigo() {
        LinearLayout col = Ui.tela(this, Ui.FUNDO);
        Ui.add(col, Ui.texto(this, "Configurar o celular da mãe", 28, Ui.TEXTO, true), 0);
        Ui.add(col, Ui.texto(this,
                "Abra o Help! no SEU celular (modo filho) e copie aqui o código que aparece lá.",
                18, Ui.CINZA, false), 10);
        Ui.add(col, Ui.texto(this, "Código", 18, Ui.TEXTO, true), 20);
        EditText cod = Ui.campo(col, "Ex.: ABCDE-23456", false);
        Ui.add(col, Ui.texto(this, "Seu número de telefone (para o botão \"Ligar para meu filho\")",
                18, Ui.TEXTO, true), 20);
        EditText tel = Ui.campo(col, "Ex.: 21999998888", true);
        tel.setText(Cfg.p(this).getString("telFilho", ""));

        Ui.botao(col, "Salvar e continuar", Ui.AZUL, 22, v -> {
            String c = Cfg.limparCodigo(cod.getText().toString());
            if (c.length() < 8) {
                Toast.makeText(this, "Código incompleto. Confira no seu celular.", Toast.LENGTH_LONG).show();
                return;
            }
            // Reinicia o serviço para ele passar a usar o código novo
            stopService(new Intent(this, MaeService.class));
            Cfg.p(this).edit()
                    .remove("ultimoIdMae")
                    .putString("codigo", c)
                    .putString("telFilho", tel.getText().toString().trim())
                    .apply();
            modoConfig = true;
            montar();
        });
    }

    // ---------- Passo 2: permissões ----------

    private boolean temNotificacao() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean temSobreposicao() {
        return Settings.canDrawOverlays(this);
    }

    private boolean temBateriaLivre() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private boolean temTelaCheia() {
        if (Build.VERSION.SDK_INT < 34) return true;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        return nm != null && nm.canUseFullScreenIntent();
    }

    private boolean essenciaisProntos() {
        return temNotificacao() && temSobreposicao() && temBateriaLivre();
    }

    private void item(LinearLayout col, boolean ok, String nome, String botao, Runnable acao) {
        Ui.add(col, Ui.texto(this, (ok ? "✅  " : "❌  ") + nome, 20, ok ? Ui.VERDE : Ui.VERMELHO, true), 18);
        if (!ok) Ui.botao(col, botao, Ui.AZUL, 18, v -> acao.run());
    }

    private void montarChecklist() {
        LinearLayout col = Ui.tela(this, Ui.FUNDO);
        Ui.add(col, Ui.texto(this, "Preparar o celular da mãe", 28, Ui.TEXTO, true), 0);
        Ui.add(col, Ui.texto(this, "Toque em cada botão e permita. Quando tudo estiver ✅, está pronto.",
                17, Ui.CINZA, false), 8);

        item(col, temNotificacao(), "Notificações", "Permitir notificações", () ->
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1));

        item(col, temSobreposicao(), "Aparecer por cima dos outros apps", "Abrir e ativar", () -> {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            abrir(i);
        });

        item(col, temBateriaLivre(), "Bateria sem restrição", "Permitir", () -> {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            abrir(i);
        });

        item(col, temTelaCheia(), "Alertas em tela cheia (reserva)", "Abrir e ativar", () -> {
            if (Build.VERSION.SDK_INT >= 34) {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:" + getPackageName()));
                abrir(i);
            }
        });

        item(col, Cfg.rustdeskInstalado(this), "RustDesk instalado", "Instalar RustDesk",
                () -> Cfg.abrirPlayStore(this));

        Ui.add(col, Ui.texto(this,
                "Importante no Samsung:\n"
                        + "• Configurações > Bateria > Limites de uso em segundo plano > Apps nunca suspensos: "
                        + "adicione o Help! e o RustDesk.\n"
                        + "• Configurações > Assistência do aparelho > Reinício automático: desligue.\n"
                        + "• No RustDesk: ative o controle de entrada, crie a senha permanente e ligue "
                        + "\"iniciar ao ligar o celular\".",
                16, Ui.TEXTO, false), 22);

        Ui.add(col, Ui.texto(this, "Testes", 22, Ui.TEXTO, true), 24);
        Ui.botao(col, "🧪 Mandar teste para o celular do filho", Ui.ROXO, 18, v ->
                Ntfy.enviar(Cfg.topicoFilho(this), "🧪 Teste do celular da mãe",
                        "Está funcionando! As mensagens chegam aqui.", 3, null,
                        ok -> runOnUiThread(() -> Toast.makeText(this,
                                ok ? "Enviado! Confira no seu celular." : "Não enviou. Tem internet?",
                                Toast.LENGTH_LONG).show())));
        Ui.botao(col, "🧪 Ver como aparece uma mensagem", Ui.ROXO, 18, v ->
                AlertaActivity.mostrar(this, AlertaActivity.TIPO_MENSAGEM,
                        "Teste: é assim que vão aparecer as mensagens do seu filho."));

        Ui.botao(col, "Trocar código ou telefone", Ui.CINZA, 18, v -> {
            Cfg.p(this).edit().putString("codigo", "").apply();
            montar();
        });

        Ui.botao(col, essenciaisProntos() ? "✅ PRONTO! Ir para a tela da mãe" : "Ir para a tela da mãe mesmo assim",
                Ui.VERDE, 20, v -> {
                    modoConfig = false;
                    montar();
                });
    }

    private void abrir(Intent i) {
        try { startActivity(i); } catch (Exception e) {
            Intent j = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            try { startActivity(j); } catch (Exception ignored) { }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        montar();
    }

    // ---------- Tela do dia a dia ----------

    private void montarInicio() {
        LinearLayout col = Ui.tela(this, Ui.FUNDO);
        TextView ola = Ui.add(col, Ui.texto(this, "Olá, mãe! 💙", 34, Ui.TEXTO, true), 0);
        ola.setGravity(Gravity.CENTER);

        caixaInternet = Ui.caixa(col, "", Ui.CINZA);
        caixaInternet.setTextSize(24);
        caixaInternet.setOnClickListener(v -> Cfg.abrirPainelInternet(this));
        atualizarInternet();

        Ui.botao(col, "🆘\nPRECISO DE AJUDA", Ui.VERMELHO, 32, v -> pedirAjuda());

        caixaResposta = Ui.add(col, Ui.texto(this, "", 22, Ui.TEXTO, true), 10);
        caixaResposta.setGravity(Gravity.CENTER);

        String tel = Cfg.p(this).getString("telFilho", "");
        if (!tel.isEmpty()) {
            Ui.botao(col, "📞  LIGAR PARA MEU FILHO", Ui.AZUL, 26, v -> Cfg.ligarPara(this, tel));
        }

        Ui.botao(col, "📶  INTERNET / WI-FI", Ui.VERDE, 24, v -> Cfg.abrirPainelInternet(this));

        TextView cfg = Ui.add(col, Ui.texto(this, "Configurações (segure o dedo aqui)", 14,
                Color.parseColor("#9E9E9E"), false), 40);
        cfg.setGravity(Gravity.CENTER);
        cfg.setOnLongClickListener(v -> {
            modoConfig = true;
            montar();
            return true;
        });

        handler.postDelayed(atualizar, 3000);
    }

    private void atualizarInternet() {
        if (caixaInternet == null) return;
        if (Cfg.temInternet(this)) {
            String tipo = Cfg.tipoInternet(this);
            caixaInternet.setText("✅ Você está com internet" + ("wifi".equals(tipo) ? "\n(Wi-Fi)" :
                    "dados".equals(tipo) ? "\n(Dados móveis)" : ""));
            caixaInternet.setBackground(Ui.fundo(Ui.VERDE, Ui.dp(this, 16)));
        } else {
            caixaInternet.setText("❌ Você está SEM internet\nToque aqui para arrumar");
            caixaInternet.setBackground(Ui.fundo(Ui.VERMELHO, Ui.dp(this, 16)));
        }
    }

    private void pedirAjuda() {
        caixaResposta.setText("Avisando seu filho…");
        caixaResposta.setTextColor(Ui.TEXTO);
        Ntfy.enviar(Cfg.topicoFilho(this), "🆘 A mãe pediu ajuda!",
                "Abra o Help! para responder ou controlar o celular dela.", 5, "sos",
                ok -> runOnUiThread(() -> {
                    if (ok) {
                        caixaResposta.setText("✅ Pronto! Seu filho foi avisado.");
                        caixaResposta.setTextColor(Ui.VERDE);
                    } else {
                        caixaResposta.setText("❌ Não deu para avisar (sem internet).\nToque em LIGAR PARA MEU FILHO.");
                        caixaResposta.setTextColor(Ui.VERMELHO);
                    }
                }));
    }
}
