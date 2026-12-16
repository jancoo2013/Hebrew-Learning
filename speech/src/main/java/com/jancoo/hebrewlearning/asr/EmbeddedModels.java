package com.jancoo.hebrewlearning.asr;

import android.content.Context;
import android.content.res.AssetManager;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Properties;

final class EmbeddedModels {
    static final String WHISPER_FILE = "whisper/model.bin";
    static final String[] ZIPFORMER_FILES = {
        "encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt"
    };

    static final class Unavailable extends IOException {
        final Recognition.Status status;
        private static final long serialVersionUID = 1L;

        Unavailable(Recognition.Status status) {
            super(status.name());
            this.status = status;
        }
    }

    private final AssetManager assets;
    private final Path modelCache;
    private final Properties manifest = new Properties();

    EmbeddedModels(Context context) throws IOException {
        this(context, context.getCodeCacheDir());
    }

    EmbeddedModels(Context context, File privateDirectory) throws IOException {
        assets = context.getAssets();
        modelCache = new File(privateDirectory, "hebrew-models").toPath();
        try (InputStream input = assets.open("models/manifest.properties")) {
            manifest.load(input);
        } catch (FileNotFoundException missing) {
            throw new Unavailable(Recognition.Status.MODEL_MISSING);
        }
    }

    String describe(Recognition.Kind kind) {
        String name = kind == Recognition.Kind.WHISPER ? "whisper" : "zipformer";
        return manifest.getProperty(name + ".configuration", "absent") + " / "
                + manifest.getProperty(name + ".bytes", "0") + " bytes";
    }

    AssetManager verifyWhisper(Recognition.Control control) throws IOException {
        try (InputStream input = open(WHISPER_FILE)) {
            verify(WHISPER_FILE, input, null, control);
        }
        return assets;
    }

    String zipformerDirectory(Recognition.Control control) throws IOException {
        Path directory = modelCache.resolve("zipformer");
        Files.createDirectories(directory);
        for (String name : ZIPFORMER_FILES) {
            String asset = "zipformer/" + name;
            Path destination = directory.resolve(name);
            Path temporary = directory.resolve(name + ".tmp");
            Files.deleteIfExists(temporary);
            if (Files.isRegularFile(destination)) {
                try (InputStream input = Files.newInputStream(destination)) {
                    verify(asset, input, null, control);
                    continue;
                } catch (Unavailable invalid) {
                    if (invalid.status != Recognition.Status.MODEL_CORRUPT) throw invalid;
                }
            }
            try {
                try (InputStream input = open(asset);
                     OutputStream output = Files.newOutputStream(temporary)) {
                    verify(asset, input, output, control);
                }
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        return directory.toString();
    }

    private InputStream open(String asset) throws IOException {
        try {
            return assets.open("models/" + asset, AssetManager.ACCESS_STREAMING);
        } catch (FileNotFoundException missing) {
            throw new Unavailable(Recognition.Status.MODEL_MISSING);
        }
    }

    private void verify(String asset, InputStream input, OutputStream copy,
                        Recognition.Control control) throws IOException {
        String entry = manifest.getProperty(asset);
        if (entry == null) throw new Unavailable(Recognition.Status.MODEL_MISSING);
        String[] fields = entry.split(",", -1);
        if (fields.length != 2) throw new Unavailable(Recognition.Status.MODEL_CORRUPT);
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
        byte[] buffer = new byte[256 * 1024];
        long total = 0;
        int size;
        while ((size = input.read(buffer)) != -1) {
            if (control.cancelled()) throw new Unavailable(Recognition.Status.CANCELLED);
            if (control.expired()) throw new Unavailable(Recognition.Status.TIMEOUT);
            digest.update(buffer, 0, size);
            if (copy != null) copy.write(buffer, 0, size);
            total += size;
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte value : digest.digest()) {
            hex.append(Character.forDigit((value >>> 4) & 15, 16));
            hex.append(Character.forDigit(value & 15, 16));
        }
        if (!Long.toString(total).equals(fields[0]) || !hex.toString().equals(fields[1])) {
            throw new Unavailable(Recognition.Status.MODEL_CORRUPT);
        }
    }
}
