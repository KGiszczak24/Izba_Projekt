package org.example;

public record Pracownik(
        Integer pracownikId,
        String imie,
        String nazwisko,
        String pesel,
        String email,
        String telefon,
        String dzial,
        String rola,
        String hasloHash,
        boolean aktywny
) {
}
