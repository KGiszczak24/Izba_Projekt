package org.example;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class AnalizatorObjawow {
    private final List<Choroba> listaChorob;
    private final Zgloszenie zgloszenie;

    public AnalizatorObjawow(List<Choroba> listaChorob, Zgloszenie zgloszenie) {
        this.listaChorob = listaChorob;
        this.zgloszenie = zgloszenie;
    }

    public Map<Choroba, Float> analizuj() {
        Map<Choroba, Float> wyniki = new HashMap<>();

        for (Choroba choroba : listaChorob) {
            float punktyZaObjawy = obliczPunktyDlaChoroby(choroba);
            float maxPunkty = obliczMaksymalneMozliwePunkty(choroba);

            if (punktyZaObjawy > 0) {
                float procentDopasowania = (punktyZaObjawy / maxPunkty);
                float wynikFinalny = punktyZaObjawy;

                if (procentDopasowania < 0.25) {
                    wynikFinalny *= 0.2;
                }

                wynikFinalny += choroba.wagaCci();
                wynikFinalny *= choroba.wspolczynnikJgp();

                if (procentDopasowania > 0.7) {
                    wynikFinalny *= 1.3;
                }

                wyniki.put(choroba, wynikFinalny);
            }
        }
        return wyniki;
    }

    private float obliczMaksymalneMozliwePunkty(Choroba choroba) {
        return (float) choroba.objawyZWagami().values().stream().mapToInt(Integer::intValue).sum();
    }

    private float obliczPunktyDlaChoroby(Choroba choroba) {
        float suma = 0;
        Map<Objaw, Integer> wzorzec = choroba.objawyZWagami();

        for (Objaw o : zgloszenie.listaObjawow()) {
            Integer waga = wzorzec.entrySet().stream()
                    .filter(e -> e.getKey().objawId().equals(o.objawId()))
                    .map(Map.Entry::getValue)
                    .findFirst()
                    .orElse(0);
            suma += waga;
        }
        return suma;
    }

    public String wyliczFinalneRyzyko(Map<Choroba, Float> wyniki) {
        if (czyParametryKrytyczne()) return "wysokie";

        List<Map.Entry<Choroba, Float>> posortowane = wyniki.entrySet().stream()
                .sorted((e1, e2) -> e2.getValue().compareTo(e1.getValue()))
                .collect(Collectors.toList());

        if (posortowane.isEmpty()) return "niskie";

        boolean realneZagrozenie = posortowane.stream()
                .filter(e -> "wysokie".equalsIgnoreCase(e.getKey().poziomRyzyka()))
                .anyMatch(e -> e.getValue() >= 20.0);

        if (realneZagrozenie) return "wysokie";

        float najwyzszyWynik = posortowane.get(0).getValue();

        if (najwyzszyWynik >= 45) return "wysokie";
        if (najwyzszyWynik >= 18) return "srednie";

        return "niskie";
    }

    private boolean czyParametryKrytyczne() {
        if (zgloszenie.saturacja() != null && zgloszenie.saturacja() < 92) return true;
        if (zgloszenie.tetno() != null && (zgloszenie.tetno() > 130 || zgloszenie.tetno() < 45)) return true;
        if (zgloszenie.glukoza() != null && (zgloszenie.glukoza() < 55 || zgloszenie.glukoza() > 300)) return true;
        if (zgloszenie.cisnienieS() != null && (zgloszenie.cisnienieS() > 180 || zgloszenie.cisnienieS() < 90)) return true;
        if (zgloszenie.temperatura() != null && (zgloszenie.temperatura() >= 40.0 || zgloszenie.temperatura() < 35.0)) return true;
        return false;
    }
}