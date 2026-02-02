package org.example;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;


public record Zgloszenie(
        Integer zgloszenieId,
        Pacjent pacjent,
        Pracownik pracownikIzby,
        LocalDateTime data,
        List<Objaw> listaObjawow,
        Map<Choroba, Float> dopasowaneChoroby,
        String ocenaRyzyka,
        String statusZgloszenia,
        Integer cisnienieS,
        Integer cisnienieR,
        Integer tetno,
        Double temperatura,
        Integer saturacja,
        Integer glukoza,
        String opisDodatkowy,
        List<BazaDanych.InfoOPliku> sciezkiPlikow,
        String odpowiedzPracownika
) {
}