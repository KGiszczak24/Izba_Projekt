package org.example.service;

import org.example.BazaDanych;
import org.example.Pacjent;
import org.example.PacjentLogowanie;
import org.example.Zgloszenie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class PacjentService {
    private final BazaDanych db;
    private final PasswordEncoder passwordEncoder;

    public PacjentService(BazaDanych db, PasswordEncoder passwordEncoder) {
        this.db = db;
        this.passwordEncoder = passwordEncoder;
    }

    public Optional<Pacjent> zaloguj(String pesel, String haslo){
        Optional<PacjentLogowanie> optionalDaneLogowania = db.pobierzDaneLogowania(pesel);

        if(optionalDaneLogowania.isEmpty()){
            return Optional.empty();
        }

        PacjentLogowanie dane = optionalDaneLogowania.get();

        if(passwordEncoder.matches(haslo, dane.hasloHash())){

            return db.pobierzPacjenta(dane.pacjentId());
        } else {
            return Optional.empty();
        }
    }

    public boolean zarejestruj(Pacjent pacjentRejestracja){
        if(db.peselIstnieje(pacjentRejestracja.pesel())){
            return false;
        }
        List<String> choroby = pacjentRejestracja.choroby() != null ? pacjentRejestracja.choroby() : new ArrayList<>();

        String haslo = passwordEncoder.encode(pacjentRejestracja.hasloHash());

        Pacjent nowyPacjent = new Pacjent(
                null,
                pacjentRejestracja.imie(),
                pacjentRejestracja.nazwisko(),
                pacjentRejestracja.pesel(),
                pacjentRejestracja.data_urodzenia(),
                pacjentRejestracja.plec(),
                pacjentRejestracja.email(),
                pacjentRejestracja.telefon(),
                choroby,
                pacjentRejestracja.alergie(),
                pacjentRejestracja.leki(),
                haslo,
                pacjentRejestracja.aktywny()
        );

        return db.zarejestrujPacjenta(nowyPacjent);
    }

}