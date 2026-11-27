package com.ajudadamae;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Liga o app sozinho quando o celular reinicia ou quando o app é atualizado. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String papel = Cfg.papel(c);
        if (papel == null || Cfg.codigo(c).isEmpty()) return;
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(i.getAction());
        if ("mae".equals(papel)) MaeService.iniciar(c, boot);
        else if ("filho".equals(papel)) FilhoService.iniciar(c);
    }
}
