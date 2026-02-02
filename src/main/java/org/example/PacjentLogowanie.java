package org.example;

public record PacjentLogowanie(
        Integer pacjentId,
        String PESEL,
        String hasloHash
) {}
