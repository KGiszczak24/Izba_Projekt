package org.example.controller;

import org.example.Pacjent;
import org.example.Pracownik;
import org.example.dto.LoginRequest;
import org.example.BazaDanych;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@CrossOrigin(origins = "*")
public class AdminController {

    private final BazaDanych db;
    private final BCryptPasswordEncoder bc;

    public AdminController(BazaDanych db, BCryptPasswordEncoder bc) {
        this.db = db;
        this.bc = bc;
    }

    @GetMapping("/pacjenci")
    public List<Pacjent> listaPacjentow() {
        return db.pobierzWszystkichPacjentow();
    }

    @GetMapping("/pacjenci/{id}")
    public ResponseEntity<Pacjent> pobierzPacjenta(@PathVariable int id) {
        return db.pobierzPacjenta(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/pacjenci/dezaktywuj/{id}")
    public ResponseEntity<?> dezaktywujPacjenta(@PathVariable int id) {
        if (db.zmienStatusPacjenta(id, false)) return ResponseEntity.ok().build();
        return ResponseEntity.badRequest().build();
    }

    @PatchMapping("/pacjenci/aktywuj/{id}")
    public ResponseEntity<?> aktywujPacjenta(@PathVariable int id) {
        if (db.zmienStatusPacjenta(id, true)) return ResponseEntity.ok().build();
        return ResponseEntity.badRequest().build();
    }

    @PostMapping("/pacjenci/dodaj")
    public ResponseEntity<?> dodajPacjenta(@RequestBody Pacjent p) {
        if (db.peselIstnieje(p.pesel())) return ResponseEntity.badRequest().body("PESEL istnieje");

        String zahashowaneHaslo = bc.encode(p.hasloHash());
        Pacjent pacjentDoZapisu = new Pacjent(
                0, p.imie(), p.nazwisko(), p.pesel(),
                p.data_urodzenia(), p.plec(), p.email(), p.telefon(),
                p.choroby(), p.alergie(), p.leki(), zahashowaneHaslo, true
        );

        boolean sukces = db.zarejestrujPacjenta(pacjentDoZapisu);
        return sukces ? ResponseEntity.ok().build() : ResponseEntity.status(500).build();
    }

    @PutMapping("/pacjenci/edytuj/{id}")
    public ResponseEntity<?> edytujPacjenta(@PathVariable int id, @RequestBody Map<String, String> body) {
        boolean sukces = db.adminEdytujPacjenta(
                id,
                body.get("imie"),
                body.get("nazwisko"),
                body.get("pesel"),
                body.get("email")
        );
        return sukces ? ResponseEntity.ok().build() : ResponseEntity.status(500).build();
    }

    @PatchMapping("/pacjenci/reset-hasla/{id}")
    public ResponseEntity<?> resetHaslaPacjenta(@PathVariable int id) {
        return db.pobierzPacjenta(id).map(p -> {
            String noweHasloHash = bc.encode(p.pesel());
            boolean sukces = db.adminResetHaslaSynchronizowany(p.pesel(), noweHasloHash);
            return sukces ? ResponseEntity.ok("Hasło zresetowane") : ResponseEntity.status(500).build();
        }).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/pracownicy")
    public List<Pracownik> listaPracownikow() {
        return db.pobierzWszystkichPracownikow();
    }

    @GetMapping("/pracownicy/{id}")
    public ResponseEntity<Pracownik> pobierzPracownika(@PathVariable int id) {
        return db.pobierzPracownika(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/pracownicy/edytuj/{id}")
    public ResponseEntity<?> edytujPracownika(@PathVariable int id, @RequestBody Map<String, String> dane) {
        boolean sukces = db.edytujPracownika(
                id,
                dane.get("email"),
                dane.get("telefon"),
                dane.get("dzial"),
                dane.get("rola")
        );

        if (sukces) return ResponseEntity.ok().build();
        return ResponseEntity.badRequest().build();
    }

    @PostMapping("/pracownicy/dodaj")
    public ResponseEntity<?> dodajPracownika(@RequestBody Pracownik p) {
        try {

            String zahashowaneHaslo = bc.encode(p.hasloHash());

            Pracownik pracownikDoZapisu = new Pracownik(
                    0,
                    p.imie(),
                    p.nazwisko(),
                    p.pesel(),
                    p.email(),
                    p.telefon(),
                    p.dzial(),
                    p.rola(),
                    zahashowaneHaslo,
                    true
            );

            if (db.zarejestrujPracownika(pracownikDoZapisu)) {
                return ResponseEntity.ok(Map.of("status", "success"));
            }
            return ResponseEntity.badRequest().body("Baza danych odrzuciła zapis.");

        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("Błąd: " + e.getMessage());
        }
    }


    @PatchMapping("/pracownicy/dezaktywuj/{id}")
    public ResponseEntity<?> dezaktywuj(@PathVariable int id) {
        if (id == 1) {
            return ResponseEntity.status(403).body("Nie można dezaktywować głównego administratora systemowego.");
        }

        if (db.dezaktywujPracownika(id)) return ResponseEntity.ok("Konto wyłączone");
        return ResponseEntity.badRequest().build();
    }

    @PatchMapping("/pracownicy/aktywuj/{id}")
    public ResponseEntity<?> aktywuj(@PathVariable int id) {
        if (db.aktywujPracownika(id)) return ResponseEntity.ok("Konto zostało aktywowane");
        return ResponseEntity.badRequest().build();
    }

    @PatchMapping("/pracownicy/reset-hasla/{id}")
    public ResponseEntity<?> resetHaslaPracownika(@PathVariable int id) {
        if (id == 1) return ResponseEntity.status(403).body("Blokada admina.");

        return db.pobierzPracownika(id).map(p -> {
            String noweHasloHash = bc.encode(p.pesel());
            boolean sukces = db.adminResetHaslaSynchronizowany(p.pesel(), noweHasloHash);
            return sukces ? ResponseEntity.ok("Hasło zresetowane") : ResponseEntity.status(500).build();
        }).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/login")
    public ResponseEntity<?> loginAdmin(@RequestBody LoginRequest request) {

        return db.pobierzDaneLogowaniaPracownika(request.getPESEL())
                .map(admin -> {
                    if (bc.matches(request.getHaslo(), admin.hasloHash())) {
                        String rola = db.pobierzRolePracownika(admin.pacjentId());

                        return ResponseEntity.ok(Map.of(
                                "status", "success",
                                "id", admin.pacjentId(),
                                "rola", rola != null ? rola : "PRACOWNIK"
                        ));
                    }
                    return ResponseEntity.status(401).body("Błędne hasło.");
                })
                .orElse(ResponseEntity.status(401).body("Nie znaleziono pracownika."));
    }
}