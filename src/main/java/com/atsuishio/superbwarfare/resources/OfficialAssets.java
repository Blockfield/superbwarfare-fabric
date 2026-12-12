package com.atsuishio.superbwarfare.resources;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

final class OfficialAssets {
    private static final String NAME = "superbwarfare-0.8.9.1-mc1.21.1-133758c1.jar";
    private static final URI SOURCE =
            URI.create("https://cdn.modrinth.com/data/Cd3DYqzn/versions/oVcZKrfn/" + NAME);
    private static final String SHA256 =
            "4fdb6b20c397124c46a71a6c9db42c84930598d782506a120abfbcef4e448558";
    private static final int SIZE = 41658665;

    private OfficialAssets() {}

    static boolean valid(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) != SIZE) return false;
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) != -1; ) digest.update(buffer, 0, n);
            return SHA256.equals(HexFormat.of().formatHex(digest.digest()));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    static Path resolve(Path cache) throws IOException {
        Path jar = cache.resolve(NAME);
        if (valid(jar)) return jar;
        Files.createDirectories(cache);
        Path temp = Files.createTempFile(cache, NAME, ".part");
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()) {
            var request =
                    HttpRequest.newBuilder(SOURCE).timeout(Duration.ofMinutes(2)).GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofFile(temp));
            if (response.statusCode() != 200 || !valid(temp)) {
                throw new IOException(
                        "Invalid Superb Warfare download from "
                                + SOURCE
                                + " (HTTP "
                                + response.statusCode()
                                + ")");
            }
            Files.move(
                    temp, jar, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return jar;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted downloading " + SOURCE, e);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
