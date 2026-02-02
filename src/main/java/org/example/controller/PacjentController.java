package org.example.controller;

import org.example.BazaDanych;
import org.example.Objaw;
import org.example.Pacjent;
import org.example.Zgloszenie;
import org.example.dto.LoginRequest;
import org.example.service.PacjentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pacjenci")
@CrossOrigin(origins = "*")
public class PacjentController {

    private final PacjentService pacjentService;
    private final BazaDanych db;
    private final BCryptPasswordEncoder bc;

    public PacjentController(PacjentService pacjentService, BazaDanych db, BCryptPasswordEncoder bc) {
        this.pacjentService = pacjentService;
        this.db = db;
        this.bc = bc;
    }

    @GetMapping("/objawy")
    public ResponseEntity<List<Objaw>> pobierzObjawy() {
        return ResponseEntity.ok(db.pobierzWszystkieObjawy());
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        return pacjentService.zaloguj(request.getPESEL(), request.getHaslo())
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }

    @PostMapping("/rejestracja")
    public ResponseEntity<?> zarejestruj(@RequestBody Pacjent pacjent) {
        if (pacjentService.zarejestruj(pacjent)) {
            return ResponseEntity.ok("Zarejestrowano pomyślnie");
        } else {
            return ResponseEntity.badRequest().body("PESEL już istnieje w bazie");
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<Pacjent> pobierzProfil(@PathVariable int id) {
        return db.pobierzPacjenta(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/pesel/{pesel}")
    public ResponseEntity<Pacjent> pobierzPoPesel(@PathVariable String pesel) {
        return db.pobierzPacjentaPoPesel(pesel)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> aktualizujDane(@PathVariable int id, @RequestBody Pacjent dane) {
        boolean sukces = db.edytujDanePacjenta(
                id,
                dane.email(),
                dane.telefon(),
                dane.alergie(),
                dane.leki(),
                dane.choroby()
        );
        return sukces ? ResponseEntity.ok().build() : ResponseEntity.badRequest().build();
    }

    @PutMapping("/aktualizuj-medyczne/{pesel}")
    public ResponseEntity<?> aktualizujMedycznePoPesel(@PathVariable String pesel, @RequestBody Pacjent dane) {
        return db.pobierzPacjentaPoPesel(pesel).map(p -> {
            db.edytujDanePacjenta(p.pacjentId(), dane.email(), dane.telefon(), dane.alergie(), dane.leki(), dane.choroby());
            return ResponseEntity.ok().build();
        }).orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/aktualizuj-po-pesel/{pesel}")
    public ResponseEntity<?> aktualizujPoPesel(@PathVariable String pesel, @RequestBody Pacjent dane) {
        return db.pobierzPacjentaPoPesel(pesel).map(p -> {
            boolean sukces = db.edytujDanePacjenta(
                    p.pacjentId(),
                    dane.email(),
                    dane.telefon(),
                    dane.alergie(),
                    dane.leki(),
                    dane.choroby()
            );
            return sukces ? ResponseEntity.ok().build() : ResponseEntity.badRequest().build();
        }).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/zmien-haslo/{id}")
    public ResponseEntity<?> zmienHaslo(@PathVariable int id, @RequestBody Map<String, String> dane) {
        boolean sukces = db.zweryfikujIZmienHaslo("pacjent", "pacjent_id", id,
                dane.get("stareHaslo"), dane.get("noweHaslo"), bc);
        return sukces ? ResponseEntity.ok().build() : ResponseEntity.status(401).body("Błędne stare hasło");
    }

    @GetMapping("/{id}/zgloszenia")
    public ResponseEntity<List<Zgloszenie>> pobierzZgloszenia(@PathVariable int id) {
        return ResponseEntity.ok(db.pobierzZgloszeniaPacjenta(id));
    }

    @PostMapping("/zmien-haslo-pesel")
    public ResponseEntity<?> zmienHasloPesel(@RequestBody Map<String, String> dane) {
        String pesel = dane.get("pesel");
        String stareHaslo = dane.get("stareHaslo");
        String noweHaslo = dane.get("noweHaslo");

        if (pesel == null || stareHaslo == null || noweHaslo == null) {
            return ResponseEntity.badRequest().body("Brakujące dane");
        }

        boolean sukces = db.zmienHasloSynchronizowane(pesel, stareHaslo, noweHaslo, bc);

        if (sukces) {
            return ResponseEntity.ok("Hasło zostało zaktualizowane w systemie.");
        } else {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Błędne stare hasło lub PESEL");
        }
    }

    @PostMapping("/zmien-haslo-globalnie")
    public ResponseEntity<?> zmienHasloGlobalnie(@RequestBody Map<String, String> dane) {
        String pesel = dane.get("pesel");
        String stare = dane.get("stareHaslo");
        String nowe = dane.get("noweHaslo");

        boolean zmienionoUPacjenta = db.zmienHasloPoPesel("pacjent", "pesel", pesel, stare, nowe, bc);
        boolean zmienionoUPracownika = db.zmienHasloPoPesel("izba", "pesel", pesel, stare, nowe, bc);

        if (zmienionoUPacjenta || zmienionoUPracownika) {
            return ResponseEntity.ok("Hasło zmienione");
        }
        return ResponseEntity.status(401).body("Błędne stare hasło");
    }
}