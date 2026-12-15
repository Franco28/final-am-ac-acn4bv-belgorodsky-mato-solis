package com.lms.hidratateapp.service;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Descarga imágenes HTTPS con límites de transferencia y de memoria de decodificación. */
public final class WaterImageLoader {
    private static final int MAX_TRANSFER_BYTES = 3 * 1024 * 1024;
    private static final int MAX_SIDE_PIXELS = 1200;

    public interface Listener {
        void onSuccess(Bitmap bitmap);
        void onFailure(IOException error);
    }

    private final OkHttpClient client = new OkHttpClient.Builder()
            .followRedirects(false)
            .callTimeout(15, TimeUnit.SECONDS)
            .build();
    private Call currentCall;

    static boolean isAllowedHost(String host) {
        return "upload.wikimedia.org".equals(host) || "thumb.wikimedia.org".equals(host);
    }

    public void load(String url, Listener listener) {
        cancel();
        okhttp3.HttpUrl parsed = okhttp3.HttpUrl.parse(url);
        if (parsed == null || !parsed.isHttps()) {
            listener.onFailure(new IOException("La imagen debe usar HTTPS"));
            return;
        }
        // El artículo Wikipedia devuelve miniaturas desde Wikimedia Commons.
        if (!isAllowedHost(parsed.host())) {
            listener.onFailure(new IOException("Origen de imagen no permitido"));
            return;
        }
        Request request = new Request.Builder().url(parsed)
                .header("User-Agent", "HidrateAPP/1.0 (Aplicaciones Moviles; Android)")
                .build();
        Call call = client.newCall(request);
        currentCall = call;
        call.enqueue(new Callback() {
            @Override
            public void onFailure(Call ignored, IOException error) {
                if (!call.isCanceled()) listener.onFailure(error);
            }

            @Override
            public void onResponse(Call ignored, Response response) {
                try (Response closeable = response) {
                    if (!response.isSuccessful() || response.body() == null) {
                        throw new IOException("Imagen HTTP " + response.code());
                    }
                    String mime = response.header("Content-Type", "").toLowerCase(java.util.Locale.ROOT);
                    if (!mime.startsWith("image/jpeg") && !mime.startsWith("image/png")
                            && !mime.startsWith("image/webp")) {
                        throw new IOException("Formato de imagen no soportado");
                    }
                    // No seguimos redirecciones fuera del proveedor previsto.
                    if (!response.request().url().isHttps()
                            || !isAllowedHost(response.request().url().host())) {
                        throw new IOException("Redirección a un origen no permitido");
                    }
                    long length = response.body().contentLength();
                    if (length > MAX_TRANSFER_BYTES) {
                        throw new IOException("Imagen demasiado grande");
                    }
                    byte[] bytes;
                    try (InputStream stream = response.body().byteStream()) {
                        bytes = readLimited(stream, MAX_TRANSFER_BYTES);
                    }
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                        throw new IOException("No se pudo interpretar la imagen");
                    }
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    int sample = 1;
                    while (bounds.outWidth / sample > MAX_SIDE_PIXELS
                            || bounds.outHeight / sample > MAX_SIDE_PIXELS) {
                        sample *= 2;
                    }
                    options.inSampleSize = sample;
                    options.inPreferredConfig = Bitmap.Config.RGB_565;
                    Bitmap image = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                    if (image == null) throw new IOException("Imagen no compatible");
                    if (!call.isCanceled()) listener.onSuccess(image);
                } catch (IOException error) {
                    if (!call.isCanceled()) listener.onFailure(error);
                }
            }
        });
    }

    private static byte[] readLimited(InputStream input, int maxBytes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > maxBytes) throw new IOException("Imagen demasiado grande");
            output.write(buffer, 0, count);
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
