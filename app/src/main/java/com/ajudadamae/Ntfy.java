package com.ajudadamae;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Comunicação entre os dois celulares usando o serviço gratuito ntfy.sh.
 * Cada par de celulares usa tópicos com um código secreto aleatório.
 */
public class Ntfy {

    public static final String SERVIDOR = "https://ntfy.sh";

    public interface Recebedor {
        void aoReceber(String topico, String titulo, String mensagem, String id, long tempoMs);
    }

    public interface Resultado {
        void pronto(boolean ok);
    }

    /** Envia sem travar a tela. */
    public static void enviar(String topico, String titulo, String mensagem, int prioridade,
                              String tag, Resultado r) {
        new Thread(() -> {
            boolean ok = enviarAgora(topico, titulo, mensagem, prioridade, tag);
            if (r != null) r.pronto(ok);
        }).start();
    }

    public static boolean enviarAgora(String topico, String titulo, String mensagem, int prioridade, String tag) {
        HttpURLConnection c = null;
        try {
            JSONObject o = new JSONObject();
            o.put("topic", topico);
            o.put("message", mensagem);
            if (titulo != null) o.put("title", titulo);
            o.put("priority", prioridade);
            if (tag != null) {
                JSONArray tags = new JSONArray();
                tags.put(tag);
                o.put("tags", tags);
            }
            c = (HttpURLConnection) new URL(SERVIDOR).openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(15000);
            c.setReadTimeout(15000);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            OutputStream os = c.getOutputStream();
            os.write(o.toString().getBytes(StandardCharsets.UTF_8));
            os.close();
            int code = c.getResponseCode();
            return code >= 200 && code < 300;
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Fica conectado recebendo mensagens; reconecta sozinho se a internet cair. */
    public static class Escuta extends Thread {
        private final String topicos;
        private final Recebedor recebedor;
        private volatile boolean rodando = true;
        private volatile HttpURLConnection atual;
        private volatile String ultimoId;
        private final UltimoId salvar;

        public interface UltimoId {
            void salvar(String id);
        }

        public Escuta(String topicos, String ultimoId, Recebedor r, UltimoId salvar) {
            this.topicos = topicos;
            this.ultimoId = ultimoId;
            this.recebedor = r;
            this.salvar = salvar;
            setDaemon(true);
        }

        public void parar() {
            rodando = false;
            HttpURLConnection c = atual;
            if (c != null) {
                try { c.disconnect(); } catch (Exception ignored) { }
            }
            interrupt();
        }

        @Override
        public void run() {
            while (rodando) {
                try {
                    String url = SERVIDOR + "/" + topicos + "/json";
                    if (ultimoId != null && !ultimoId.isEmpty()) url += "?since=" + ultimoId;
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    atual = c;
                    c.setConnectTimeout(20000);
                    c.setReadTimeout(120000); // o ntfy manda um "keepalive" a cada ~45 s
                    BufferedReader br = new BufferedReader(
                            new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                    String linha;
                    while (rodando && (linha = br.readLine()) != null) {
                        try {
                            JSONObject o = new JSONObject(linha);
                            if (!"message".equals(o.optString("event"))) continue;
                            String id = o.optString("id");
                            ultimoId = id;
                            if (salvar != null) salvar.salvar(id);
                            recebedor.aoReceber(o.optString("topic"),
                                    o.has("title") ? o.optString("title") : null,
                                    o.optString("message"), id, o.optLong("time") * 1000L);
                        } catch (Exception ignored) { }
                    }
                    br.close();
                    c.disconnect();
                } catch (Exception ignored) { }
                if (!rodando) break;
                try { Thread.sleep(10000); } catch (InterruptedException e) {
                    if (!rodando) break;
                }
            }
        }
    }
}
