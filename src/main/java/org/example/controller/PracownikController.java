package org.example.controller;

import org.example.BazaDanych;
import org.example.Pracownik;
import org.example.Zgloszenie;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pracownicy")
@CrossOrigin(origins = "*")
public class PracownikController {

    private final BazaDanych db;
    private final BCryptPasswordEncoder bc;

    public PracownikController(BazaDanych db, BCryptPasswordEncoder bc) {
        this.db = db;
        this.bc = bc;
    }

    @GetMapping("/aktywne-zgloszenia")
    public ResponseEntity<List<Zgloszenie>> pobierzAktywne() {
        return ResponseEntity.ok(db.pobierzAktywneZgloszenia());
    }

    @PostMapping("/decyzja/{id}")
    public ResponseEntity<?> zapiszDecyzje(@PathVariable int id, @RequestBody Map<String, String> body) {
        try {
            String nowyStatus = body.get("status");
            String odpowiedz = body.get("odpowiedz");
            int pracownikId = Integer.parseInt(String.valueOf(body.get("pracownikId")));

            boolean sukces = db.zaktualizujStatusZgloszenia(id, nowyStatus, odpowiedz, pracownikId);

            if (sukces) {
                return ResponseEntity.ok("Decyzja została zapisana");
            } else {
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Błąd zapisu decyzji");
            }
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Błędne dane decyzji: " + e.getMessage());
        }
    }

    @GetMapping("/zgloszenie/{id}")
    public ResponseEntity<?> pobierzZgloszenie(@PathVariable int id, @RequestHeader(value = "X-User-PESEL", required = false) String pracownikPesel) {
        return db.pobierzZgloszeniePoId(id)
                .map(z -> {
                    if (pracownikPesel != null && pracownikPesel.equals(z.pacjent().pesel())) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Nie możesz rozpatrywać własnego zgłoszenia.");
                    }
                    return ResponseEntity.ok(z);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Pracownik> pobierzProfil(@PathVariable int id) {
        return db.pobierzPracownika(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> aktualizujDane(@PathVariable int id, @RequestBody Map<String, String> body) {
        String email = body.get("email");
        String telefon = body.get("telefon");

        boolean sukces = db.edytujDanePracownika(id, email, telefon);

        return sukces ? ResponseEntity.ok().build() : ResponseEntity.status(400).build();
    }

    @PostMapping("/zmien-haslo/{id}")
    public ResponseEntity<?> zmienHaslo(@PathVariable int id, @RequestBody Map<String, String> dane) {
        boolean sukces = db.zweryfikujIZmienHaslo("izba", "pracownik_id", id,
                dane.get("stareHaslo"), dane.get("noweHaslo"), bc);
        return sukces ? ResponseEntity.ok().build() : ResponseEntity.status(401).body("Błędne stare hasło");
    }

    @PostMapping("/{id}/odpowiedz")
    public ResponseEntity<?> odpowiedzNaZgloszenie(
            @PathVariable int id,
            @RequestHeader(value = "X-User-PESEL", required = false) String pracownikPesel,
            @RequestBody Map<String, String> body) {

        return db.pobierzZgloszeniePoId(id).map(z -> {
            if (pracownikPesel != null && pracownikPesel.equals(z.pacjent().pesel())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Próba oszustwa: Zapis własnego zgłoszenia.");
            }

            String odpowiedz = body.get("odpowiedz");
            String status = body.get("status");

            if (db.zapiszOdpowiedzPracownika(id, odpowiedz, status)) {
                return ResponseEntity.ok().build();
            }
            return ResponseEntity.badRequest().build();
        }).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/zmien-haslo-pesel")
    public ResponseEntity<?> zmienHasloPesel(@RequestBody Map<String, String> dane) {
        boolean sukces = db.zmienHasloPoPesel(
                "izba",
                "pracownik_id",
                dane.get("pesel"),
                dane.get("stareHaslo"),
                bc.encode(dane.get("noweHaslo")),
                bc
        );
        return sukces ? ResponseEntity.ok().build() : ResponseEntity.status(401).body("Błędne stare hasło lub PESEL");
    }
}