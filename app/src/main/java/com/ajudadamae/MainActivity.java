package com.ajudadamae;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Primeira tela: escolhe se este é o celular da mãe ou do filho. Depois disso, vai direto. */
public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String papel = Cfg.papel(this);
        if ("mae".equals(papel)) { ir(MaeActivity.class); return; }
        if ("filho".equals(papel)) { ir(FilhoActivity.class); return; }

        LinearLayout col = Ui.tela(this, Ui.FUNDO);
        TextView t = Ui.add(col, Ui.texto(this, "Help! 💙", 32, Ui.TEXTO, true), 20);
        t.setGravity(Gravity.CENTER);
        TextView s = Ui.add(col, Ui.texto(this, "De quem é este celular?", 22, Ui.CINZA, false), 16);
        s.setGravity(Gravity.CENTER);

        Ui.botao(col, "👩  Celular da MÃE", Ui.ROXO, 26, v -> {
            Cfg.p(this).edit().putString("papel", "mae").apply();
            ir(MaeActivity.class);
        });
        Ui.botao(col, "🧑  Celular do FILHO", Ui.AZUL, 26, v -> {
            if (Cfg.codigo(this).isEmpty()) {
                Cfg.p(this).edit().putString("codigo", Cfg.gerarCodigo()).apply();
            }
            Cfg.p(this).edit().putString("papel", "filho").apply();
            ir(FilhoActivity.class);
        });
        Ui.add(col, Ui.texto(this, "Instale este mesmo app nos dois celulares.", 16, Ui.CINZA, false), 24)
                .setGravity(Gravity.CENTER);
    }

    private void ir(Class<?> tela) {
        startActivity(new Intent(this, tela));
        finish();
    }
}
