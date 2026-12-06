package com.quiz.server.game;

import com.quiz.common.model.HallOfFameEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Classement global des meilleurs scores (en mémoire). */
public final class HallOfFame {

    private static final int MAX_ENTRIES = 20;

    private final List<HallOfFameEntry> entries = new ArrayList<>();

    public synchronized void record(String name, int score, String packName) {
        if (score <= 0) {
            return;
        }
        entries.add(new HallOfFameEntry(name, score, packName, System.currentTimeMillis()));
        entries.sort(Comparator.comparingInt(HallOfFameEntry::score).reversed());
        if (entries.size() > MAX_ENTRIES) {
            entries.subList(MAX_ENTRIES, entries.size()).clear();
        }
    }

    public synchronized List<HallOfFameEntry> top() {
        return List.copyOf(entries);
    }
}
