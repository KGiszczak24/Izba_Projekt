package org.example.service;

import org.example.*;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ZgloszenieService {
    private final BazaDanych db;

    public ZgloszenieService(BazaDanych db) {
        this.db = db;
    }

    public Zgloszenie stworzNoweZgloszenie(Pacjent pacjent, List<Objaw> wybraneObjawy,
                                           Integer cisS, Integer cisR, Integer tetno,
                                           Double temp, Integer sat, Integer gluk,
                                           String opis, List<MultipartFile> pliki) {

        List<Choroba> wszystkieChoroby = db.pobierzWszystkieChoroby();
        LocalDateTime teraz = LocalDateTime.now();

        List<Objaw> bezpieczneObjawy = (wybraneObjawy != null) ? wybraneObjawy : List.of();
        List<MultipartFile> bezpiecznePliki = (pliki != null) ? pliki : List.of();

        Zgloszenie daneDoAnalizy = new Zgloszenie(
                null, pacjent, null, teraz, bezpieczneObjawy,
                new HashMap<>(), "niskie", "NOWE",
                cisS, cisR, tetno, temp, sat, gluk, opis, null, null
        );

        AnalizatorObjawow analizator = new AnalizatorObjawow(wszystkieChoroby, daneDoAnalizy);
        Map<Choroba, Float> wynikiChorob = analizator.analizuj();
        String wyliczoneRyzyko = analizator.wyliczFinalneRyzyko(wynikiChorob);

        Zgloszenie finalneZgloszenie = new Zgloszenie(
                null, pacjent, null, teraz, bezpieczneObjawy,
                wynikiChorob, wyliczoneRyzyko, "NOWE",
                cisS, cisR, tetno, temp, sat, gluk, opis, null, null
        );

        try {
            db.zapiszZgloszenie(finalneZgloszenie, bezpiecznePliki);
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Błąd zapisu: " + e.getMessage());
        }

        return finalneZgloszenie;
    }
}