package org.example;

import java.util.Map;

public record Choroba(
        int chorobaId,
        String nazwa,
        String poziomRyzyka,
        float wagaCci,
        float wspolczynnikJgp,
        Map<Objaw, Integer> objawyZWagami
) {
    @Override
    public String toString() {
        String ids = objawyZWagami.keySet().stream()
                .map(o -> String.valueOf(o.objawId()))
                .collect(java.util.stream.Collectors.joining(","));

        return "Choroba[id=" + chorobaId + ", nazwa=" + nazwa + ", poziom=" + poziomRyzyka + ", objawyIds=[" + ids + "]]";
    }
}