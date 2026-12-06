package com.quiz.server.data;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.quiz.common.model.PackInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Charge les packs de questions (fichiers JSON du dossier {@code packs/} du classpath).
 * Les données sont en lecture seule après le chargement : la classe est thread-safe.
 */
public final class PackRepository {

    private static final Logger LOG = LoggerFactory.getLogger(PackRepository.class);
    private static final String BASE = "packs/";

    private final Map<String, PackData> packs;

    private PackRepository(Map<String, PackData> packs) {
        this.packs = Collections.unmodifiableMap(packs);
    }

    public static PackRepository loadFromClasspath() {
        Gson gson = new Gson();
        List<String> files = gson.fromJson(read(BASE + "index.json"), new TypeToken<List<String>>() { }.getType());
        Map<String, PackData> loaded = new LinkedHashMap<>();
        for (String file : files) {
            try (Reader reader = read(BASE + file)) {
                PackData pack = gson.fromJson(reader, PackData.class);
                pack.validate();
                loaded.put(pack.id(), pack);
                LOG.info("Pack chargé : {} ({} questions)", pack.name(), pack.questions().size());
            } catch (IOException e) {
                throw new UncheckedIOException("Lecture du pack " + file + " impossible", e);
            }
        }
        return new PackRepository(loaded);
    }

    private static Reader read(String resource) {
        InputStream in = PackRepository.class.getClassLoader().getResourceAsStream(resource);
        if (in == null) {
            throw new IllegalStateException("Ressource introuvable : " + resource);
        }
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }

    public List<PackInfo> list() {
        return packs.values().stream().map(PackData::toInfo).toList();
    }

    public Optional<PackData> find(String id) {
        return Optional.ofNullable(packs.get(id));
    }

    public int size() {
        return packs.size();
    }
}
