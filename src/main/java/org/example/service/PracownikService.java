package org.example.service;

import org.example.BazaDanych;
import org.example.PacjentLogowanie;
import org.example.Pracownik;
import org.example.Zgloszenie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Optional;

@Service
public class PracownikService {
    private final BazaDanych db;
    private final PasswordEncoder passwordEncoder;

    public PracownikService(BazaDanych db, PasswordEncoder passwordEncoder) {
        this.db = db;
        this.passwordEncoder = passwordEncoder;
    }

    public Optional<Pracownik> zaloguj(String pesel, String haslo) {
        Optional<PacjentLogowanie> daneLogowania = db.pobierzDaneLogowaniaPracownika(pesel);

        if (daneLogowania.isEmpty()) return Optional.empty();

        if (passwordEncoder.matches(haslo, daneLogowania.get().hasloHash())) {
            return db.pobierzPracownika(daneLogowania.get().pacjentId());
        }
        return Optional.empty();
    }

    public List<Zgloszenie> pobierzKolejkeDoAnalizy() {
        return db.pobierzWszystkieZgloszenia();
    }

    public boolean zarejestruj(Pracownik p, String suroweHaslo) {
        String zahashowane = passwordEncoder.encode(suroweHaslo);

        Pracownik nowyPracownik = new Pracownik(
                null,
                p.imie(),
                p.nazwisko(),
                p.pesel(),
                p.email(),
                p.telefon(),
                p.dzial(),
                p.rola(),
                zahashowane,
                p.aktywny()
        );

        return db.zarejestrujPracownika(nowyPracownik);
    }

    public boolean zaktualizujMojeDane(int id, String email, String telefon) {
        return db.edytujDanePracownika(id, email, telefon);
    }

    public boolean czyAdmin(Pracownik p) {
        return p != null && "ADMIN".equalsIgnoreCase(p.rola());
    }
}