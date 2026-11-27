package com.ajudadamae;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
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

import org.json.JSONObject;

/** Tela do celular do filho: status da mãe, controle, mensagens e configuração. */
public class FilhoActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean modoConfig = false;
    private TextView caixaOnline, linhaDetalhes;

    private static final String[] RAPIDAS = {
            "Mãe, toque no botão verde que apareceu.",
            "Mãe, já vou mexer no seu celular. Não toque em nada.",
            "Mãe, pronto! Já arrumei.",
            "Mãe, liga os dados móveis.",
            "Mãe, me liga quando puder.",
            "Mãe, coloca o celular para carregar."
    };

    private final Runnable atualizar = new Runnable() {
        @Override
        public void run() {
            atualizarStatus();
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Cfg.criarCanais(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        FilhoService.iniciar(this);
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
        if (modoConfig) montarConfig();
        else montarInicio();
    }

    private String mae() { return Cfg.topicoMae(this); }

    // ---------- Tela principal ----------

    private void montarInicio() {
        LinearLayout col = Ui.tela(this, Ui.FUNDO);
        Ui.add(col, Ui.texto(this, "Celular da mãe", 28, Ui.TEXTO, true), 0);

        caixaOnline = Ui.caixa(col, "", Ui.CINZA);
        linhaDetalhes = Ui.add(col, Ui.texto(this, "", 18, Ui.TEXTO, false), 8);
        atualizarStatus();

        Ui.botao(col, "🔄  Atualizar agora", Ui.CINZA, 18, v ->
                enviar(Cfg.CMD_STATUS, "Pedindo atualização…"));

        Ui.add(col, Ui.texto(this, "Controlar", 22, Ui.TEXTO, true), 24);
        Ui.botao(col, "🖥️  CONTROLAR CELULAR DA MÃE", Ui.AZUL, 22, v -> controlar());
        Ui.botao(col, "📲  Pedir para ela liberar o acesso", Ui.ROXO, 18, v ->
                enviar(Cfg.CMD_RUSTDESK, "Pedido enviado. Vai aparecer uma tela roxa no celular dela."));
        Ui.add(col, Ui.texto(this,
                "Use \"Pedir para liberar\" se o RustDesk não conectar (ex.: depois que o celular dela reiniciou).",
                14, Ui.CINZA, false), 6);

        Ui.add(col, Ui.texto(this, "Mandar mensagem", 22, Ui.TEXTO, true), 24);
        Ui.add(col, Ui.texto(this, "Aparece em tela cheia no celular dela e é lida em voz alta.",
                14, Ui.CINZA, false), 4);
        EditText campo = Ui.campo(col, "Escreva aqui…", false);
        campo.setMinLines(2);
        Ui.botao(col, "📢  ENVIAR E FALAR NO CELULAR DELA", Ui.VERDE, 18, v -> {
            String t = campo.getText().toString().trim();
            if (t.isEmpty()) return;
            if (t.startsWith("#")) t = t.substring(1).trim();
            enviar(t, "Mensagem enviada!");
            campo.setText("");
        });

        Ui.add(col, Ui.texto(this, "Mensagens rápidas", 18, Ui.TEXTO, true), 18);
        for (String r : RAPIDAS) {
            Ui.botao(col, r, Color.parseColor("#455A64"), 16, v -> enviar(r, "Mensagem enviada!"));
        }

        Ui.botao(col, "⚙️  Configurações", Ui.CINZA, 18, v -> {
            modoConfig = true;
            montar();
        });

        handler.postDelayed(atualizar, 2000);
    }

    private void enviar(String texto, String ok) {
        Ntfy.enviar(mae(), null, texto, 4, null, sucesso -> runOnUiThread(() ->
                Toast.makeText(this, sucesso ? ok : "Não enviou. Você está com internet?",
                        Toast.LENGTH_SHORT).show()));
    }

    private void controlar() {
        if (!Cfg.rustdeskInstalado(this)) {
            Toast.makeText(this, "Instale o RustDesk primeiro.", Toast.LENGTH_LONG).show();
            Cfg.abrirPlayStore(this);
            return;
        }
        String id = Cfg.p(this).getString("idRustMae", "");
        if (!id.isEmpty()) {
            Cfg.copiar(this, id);
            Toast.makeText(this, "ID da mãe copiado (" + id + "). Se ela não aparecer na lista, cole e conecte.",
                    Toast.LENGTH_LONG).show();
        }
        Cfg.abrirRustdesk(this);
    }

    private void atualizarStatus() {
        if (caixaOnline == null) return;
        SharedPreferences p = Cfg.p(this);
        long ultimo = p.getLong("ultimoSinal", 0);
        if (ultimo == 0) {
            caixaOnline.setText("⏳ Esperando o primeiro sinal do celular dela");
            caixaOnline.setBackground(Ui.fundo(Ui.CINZA, Ui.dp(this, 16)));
            linhaDetalhes.setText("Instale e configure o app no celular dela com o código das Configurações.");
            return;
        }
        long idade = System.currentTimeMillis() - ultimo;
        boolean online = idade < 25 * 60 * 1000L;
        caixaOnline.setText((online ? "🟢 Conectada" : "🔴 Sem sinal") + "\núltimo sinal " + Cfg.haQuantoTempo(ultimo));
        caixaOnline.setBackground(Ui.fundo(online ? Ui.VERDE : Ui.VERMELHO, Ui.dp(this, 16)));

        StringBuilder sb = new StringBuilder();
        try {
            JSONObject o = new JSONObject(p.getString("status", "{}"));
            int b = o.optInt("b", -1);
            if (b >= 0) sb.append("🔋 Bateria: ").append(b).append("%")
                    .append(o.optBoolean("c") ? " (carregando)" : "").append("\n");
            String n = o.optString("n", "");
            sb.append("📶 Internet: ").append("wifi".equals(n) ? "Wi-Fi" : "dados".equals(n) ? "Dados móveis"
                    : n.isEmpty() ? "?" : n).append("\n");
            sb.append("📷 Câmera: ").append(o.optBoolean("cam") ? "LIGADA (algum app está usando)" : "desligada");
            if (o.has("ov") && !o.optBoolean("ov")) {
                sb.append("\n⚠️ Falta permitir \"Aparecer por cima\" no celular dela");
            }
            if (o.has("rd") && !o.optBoolean("rd")) {
                sb.append("\n⚠️ RustDesk não está instalado no celular dela");
            }
        } catch (Exception ignored) { }
        linhaDetalhes.setText(sb.toString());
    }

    // ---------- Configurações ----------

    private void montarConfig() {
        LinearLayout col = Ui.tela(this, Ui.FUNDO);
        Ui.add(col, Ui.texto(this, "Configurações", 28, Ui.TEXTO, true), 0);

        Ui.add(col, Ui.texto(this, "Código para digitar no celular da mãe:", 18, Ui.TEXTO, true), 18);
        TextView cod = Ui.caixa(col, Cfg.codigoBonito(Cfg.codigo(this)), Ui.AZUL);
        cod.setTextSize(34);
        cod.setGravity(Gravity.CENTER);
        Ui.add(col, Ui.texto(this, "Não mostre esse código para outras pessoas: ele liga os dois celulares.",
                14, Ui.CINZA, false), 6);

        Ui.add(col, Ui.texto(this, "ID do RustDesk da mãe (aparece no RustDesk do celular dela)",
                18, Ui.TEXTO, true), 22);
        EditText id = Ui.campo(col, "Ex.: 123 456 789", true);
        id.setText(Cfg.p(this).getString("idRustMae", ""));
        Ui.botao(col, "Salvar ID", Ui.AZUL, 18, v -> {
            Cfg.p(this).edit().putString("idRustMae", id.getText().toString().replace(" ", "").trim()).apply();
            Toast.makeText(this, "Salvo!", Toast.LENGTH_SHORT).show();
        });

        Ui.add(col, Ui.texto(this, "Para não perder avisos no seu Poco", 18, Ui.TEXTO, true), 22);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean livre = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        Ui.add(col, Ui.texto(this, (livre ? "✅" : "❌") + " Bateria sem restrição", 18,
                livre ? Ui.VERDE : Ui.VERMELHO, true), 8);
        if (!livre) {
            Ui.botao(col, "Permitir", Ui.AZUL, 18, v -> abrir(new Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))));
        }
        Ui.add(col, Ui.texto(this,
                "No Poco, abra também os detalhes do app e ative \"Início automático\" e, em Economia de bateria, "
                        + "escolha \"Sem restrições\".", 15, Ui.TEXTO, false), 8);
        Ui.botao(col, "Abrir detalhes do app", Ui.CINZA, 18, v -> abrir(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));

        Ui.botao(col, "🧪 Mandar mensagem de teste para a mãe", Ui.ROXO, 18, v ->
                enviar("Teste: está funcionando!", "Teste enviado!"));

        Ui.botao(col, "⬅️  Voltar", Ui.VERDE, 20, v -> {
            modoConfig = false;
            montar();
        });
    }

    private void abrir(Intent i) {
        try { startActivity(i); } catch (Exception ignored) { }
    }
}
