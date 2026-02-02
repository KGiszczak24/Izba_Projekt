package org.example;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record Pacjent(
        Integer pacjentId,
        String imie,
        String nazwisko,
        String pesel,
        String data_urodzenia,
        String plec,
        String email,
        String telefon,
        List<String> choroby,
        String alergie,
        String leki,
        @JsonProperty("haslo") String hasloHash,
        boolean aktywny
) {}