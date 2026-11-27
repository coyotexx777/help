package com.ajudadamae;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Ajudantes para montar telas com letras e botões grandes. */
public class Ui {

    public static final int AZUL = Color.parseColor("#1E88E5");
    public static final int VERDE = Color.parseColor("#2E7D32");
    public static final int VERMELHO = Color.parseColor("#C62828");
    public static final int LARANJA = Color.parseColor("#EF6C00");
    public static final int CINZA = Color.parseColor("#616161");
    public static final int ROXO = Color.parseColor("#6A1B9A");
    public static final int FUNDO = Color.parseColor("#F5F7FA");
    public static final int TEXTO = Color.parseColor("#1A1A1A");

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    /** Cria a tela com rolagem e devolve a coluna onde colocar os itens. */
    public static LinearLayout tela(Activity a, int fundo) {
        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(fundo);
        sv.setFillViewport(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 20);
        col.setPadding(p, dp(a, 36), p, p);
        sv.addView(col);
        a.setContentView(sv);
        return col;
    }

    public static TextView texto(Context c, String s, float sp, int cor, boolean negrito) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(cor);
        if (negrito) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    public static TextView add(LinearLayout col, TextView t, int margemTopoDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(col.getContext(), margemTopoDp);
        col.addView(t, lp);
        return t;
    }

    public static Button botao(LinearLayout col, String texto, int cor, float sp, View.OnClickListener l) {
        Context c = col.getContext();
        Button b = new Button(c);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setStateListAnimator(null);
        int p = dp(c, 18);
        b.setPadding(p, p, p, p);
        b.setBackground(fundo(cor, dp(c, 18)));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 14);
        col.addView(b, lp);
        return b;
    }

    public static GradientDrawable fundo(int cor, int raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(raio);
        return g;
    }

    /** Caixa colorida com texto (usada para mostrar status). */
    public static TextView caixa(LinearLayout col, String s, int cor) {
        Context c = col.getContext();
        TextView t = texto(c, s, 22, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        int p = dp(c, 16);
        t.setPadding(p, p, p, p);
        t.setBackground(fundo(cor, dp(c, 16)));
        add(col, t, 12);
        return t;
    }

    public static EditText campo(LinearLayout col, String dica, boolean numero) {
        Context c = col.getContext();
        EditText e = new EditText(c);
        e.setHint(dica);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        e.setTextColor(TEXTO);
        e.setBackground(fundo(Color.WHITE, dp(c, 12)));
        int p = dp(c, 14);
        e.setPadding(p, p, p, p);
        if (numero) e.setInputType(InputType.TYPE_CLASS_PHONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        col.addView(e, lp);
        return e;
    }
}
