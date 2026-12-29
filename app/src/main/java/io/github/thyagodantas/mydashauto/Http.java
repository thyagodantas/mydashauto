package io.github.thyagodantas.mydashauto;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;

/** Plain downloads for the free map, weather and route services. */
final class Http {
    private Http() {}

    static String text(String url) throws IOException { return new String(bytes(url), StandardCharsets.UTF_8); }

    static byte[] bytes(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(8_000);
            c.setReadTimeout(12_000);
            c.setRequestProperty("User-Agent", "MyDashAuto/1.0");
            byte[] b = readAll(c.getInputStream());
            boolean zipped = b.length > 2 && b[0] == 0x1f && b[1] == (byte) 0x8b;
            return zipped ? readAll(new GZIPInputStream(new ByteArrayInputStream(b))) : b;
        } finally {
            c.disconnect();
        }
    }

    /** Reads to the end and closes the stream. */
    static byte[] readAll(InputStream source) throws IOException {
        try (InputStream in = source) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16_384];
            for (int n; (n = in.read(buffer)) >= 0; ) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }
}
