package com.lms.hidratateapp.model.repository;

import com.lms.hidratateapp.model.WaterArticle;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Obtiene el texto y la URL de imagen de Wikipedia fuera del hilo principal. */
public final class WaterArticleRepository {
    private static final String API_URL = "https://es.wikipedia.org/w/api.php?" +
            "action=query&format=json&formatversion=2&prop=extracts%7Cpageimages&" +
            "exintro=1&explaintext=1&piprop=thumbnail&pithumbsize=640&titles=Agua";
    private static final int MAX_JSON_BYTES = 256 * 1024;

    public interface Listener {
        void onSuccess(WaterArticle article);
        void onError(IOException error);
    }

    private final OkHttpClient client = new OkHttpClient.Builder()
            .followRedirects(false)
            .callTimeout(15, TimeUnit.SECONDS)
            .build();
    private Call currentCall;

    public void load(Listener listener) {
        cancel();
        Request request = new Request.Builder()
                .url(API_URL)
                .header("User-Agent", "HidrateAPP/1.0 (Aplicaciones Moviles; Android)")
                .build();
        Call call = client.newCall(request);
        currentCall = call;
        call.enqueue(new Callback() {
            @Override
            public void onFailure(Call ignored, IOException error) {
                if (!call.isCanceled()) listener.onError(error);
            }

            @Override
            public void onResponse(Call ignored, Response response) {
                try (Response closeable = response) {
                    if (!response.isSuccessful() || response.body() == null) {
                        throw new IOException("Error HTTP: " + response.code());
                    }
                    long length = response.body().contentLength();
                    if (length > MAX_JSON_BYTES) {
                        throw new IOException("Respuesta demasiado grande");
                    }
                    String json;
                    try (InputStream stream = response.body().byteStream()) {
                        json = new String(readLimited(stream, MAX_JSON_BYTES),
                                StandardCharsets.UTF_8);
                    }
                    WaterArticle article = parse(json);
                    if (!call.isCanceled()) listener.onSuccess(article);
                } catch (IOException | JSONException error) {
                    if (!call.isCanceled()) listener.onError(new IOException(
                            "No se pudo leer el artículo de Wikipedia", error));
                }
            }
        });
    }

    static WaterArticle parse(String json) throws JSONException, IOException {
        JSONObject response = new JSONObject(json);
        JSONObject query = response.optJSONObject("query");
        if (query == null) throw new IOException("Respuesta sin resultados");
        JSONArray pages = query.optJSONArray("pages");
        if (pages == null || pages.length() == 0) {
            throw new IOException("Wikipedia no devolvió páginas");
        }
        JSONObject page = pages.getJSONObject(0);
        if (page.optBoolean("missing", false)) {
            throw new IOException("Artículo no disponible");
        }
        Object extract = page.opt("extract");
        String content = extract instanceof String ? ((String) extract).trim() : "";
        if (content.isEmpty()) throw new IOException("Artículo sin texto");
        JSONObject thumbnail = page.optJSONObject("thumbnail");
        String imageUrl = thumbnail == null ? "" : thumbnail.optString("source", "");
        // Solo permitimos contenido cifrado para las imágenes remotas.
        if (!imageUrl.startsWith("https://")) imageUrl = "";
        return new WaterArticle(content, imageUrl);
    }

    private static byte[] readLimited(InputStream input, int maxBytes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (output.size() + read > maxBytes) {
                throw new IOException("Respuesta demasiado grande");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    public void cancel() {
        if (currentCall != null) {
            currentCall.cancel();
            currentCall = null;
        }
    }

    public void close() {
        cancel();
        client.dispatcher().executorService().shutdown();
        client.connectionPool().evictAll();
    }
}
