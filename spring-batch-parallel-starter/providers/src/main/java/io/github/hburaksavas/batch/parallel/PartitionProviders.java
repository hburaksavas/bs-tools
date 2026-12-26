package io.github.hburaksavas.batch.parallel;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.Resource;

/** UTF-8 text sources, one key per line. The caller owns the HTTP client and request. */
public final class PartitionProviders {
    private static final int MAX_BYTES = 1024 * 1024;
    private PartitionProviders() {}

    public static PartitionProvider lines(Resource resource) {
        return parameters -> {
            try (var input = resource.getInputStream()) { return read(input); }
        };
    }

    public static PartitionProvider http(HttpClient client, HttpRequest request) {
        return parameters -> {
            var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var input = response.body()) {
                if (response.statusCode() != 200) throw new IOException("Partition HTTP status " + response.statusCode());
                return read(input);
            }
        };
    }

    private static List<String> read(InputStream input) throws IOException {
        byte[] bytes = input.readNBytes(MAX_BYTES + 1);
        if (bytes.length > MAX_BYTES) throw new IOException("Partition source exceeds 1 MiB");
        var lines = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes))
                .toString().lines().limit(10001).toList();
        if (lines.size() > 10000) throw new IOException("Partition source exceeds 10000 rows");
        return lines;
    }
}
