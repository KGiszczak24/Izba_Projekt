package org.example.controller;

import org.example.BazaDanych;
import org.example.Objaw;
import org.example.Pacjent;
import org.example.Zgloszenie;
import org.example.service.ZgloszenieService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/zgloszenia")
public class ZgloszenieController {

    private final ZgloszenieService zgloszenieService;
    private final BazaDanych db;

    public ZgloszenieController(ZgloszenieService zgloszenieService, BazaDanych db) {
        this.zgloszenieService = zgloszenieService;
        this.db = db;
    }

    @PostMapping("/wyslij-zgloszenie")
    public String procesujFormularz(
            @RequestParam("pacjentId") Integer pacjentId,
            @RequestParam("objawy") List<Integer> objawyIds,
            @RequestParam(value = "pliki", required = false) List<MultipartFile> pliki,
            @RequestParam(value = "cisnienieS", required = false) Integer cisS,
            @RequestParam(value = "cisnienieR", required = false) Integer cisR,
            @RequestParam(value = "tetno", required = false) Integer tetno,
            @RequestParam(value = "temperatura", required = false) Double temp,
            @RequestParam(value = "saturacja", required = false) Integer sat,
            @RequestParam(value = "glukoza", required = false) Integer gluk,
            @RequestParam("opis") String opis,
            Model model) {

        Pacjent pacjent = db.pobierzPacjenta(pacjentId)
                .orElseThrow(() -> new RuntimeException("Nie znaleziono pacjenta!"));

        List<Objaw> wybraneObjawy = db.pobierzObjawyPoId(objawyIds);

        Zgloszenie wynik = zgloszenieService.stworzNoweZgloszenie(
                pacjent, wybraneObjawy, cisS, cisR, tetno, temp, sat, gluk, opis, pliki
        );

        model.addAttribute("zgloszenie", wynik);
        return "podsumowanie";
    }


    @GetMapping("/pacjent/{pacjentId}")
    public ResponseEntity<List<Zgloszenie>> pobierzHistorie(@PathVariable int pacjentId) {
        try {
            List<Zgloszenie> historia = db.pobierzZgloszeniaPacjenta(pacjentId);
            return ResponseEntity.ok(historia);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<Zgloszenie> pobierzSzczegoly(@PathVariable int id) {
        return db.pobierzZgloszeniePoId(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/zgloszenie/{id}/odpowiedz")
    public ResponseEntity<?> odpowiedzNaZgloszenie(
            @PathVariable int id,
            @RequestBody Map<String, String> body) {

        String odpowiedz = body.get("odpowiedz");
        String status = body.get("status");

        boolean sukces = db.zapiszOdpowiedzPracownika(id, odpowiedz, status);

        if (sukces) {
            return ResponseEntity.ok().build();
        } else {
            return ResponseEntity.badRequest().body("Nie można edytować zamkniętego zgłoszenia.");
        }
    }

    @GetMapping("/plik/{plikId}")
    public ResponseEntity<byte[]> wyswietlPlik(@PathVariable int plikId) {
        return db.pobierzPlik(plikId)
                .map(plik -> ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        .contentType(MediaType.parseMediaType(plik.typ()))
                        .body(plik.zawartosc()))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/api/zgloszenia/plik/{id}")
    public ResponseEntity<byte[]> pobierzPlik(@PathVariable Integer id) {

        BazaDanych.PlikZBazy plik = db.pobierzPlikZBazy(id);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + plik.nazwa() + "\"")
                .contentType(MediaType.parseMediaType(plik.typ()))
                .body(plik.dane());
    }

    @GetMapping("/wszystkie")
    public ResponseEntity<List<Zgloszenie>> pobierzWszystkieZgloszenia() {
        try {
            List<Zgloszenie> wszystkie = db.pobierzWszystkieZgloszenia();
            return ResponseEntity.ok(wszystkie);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }
}
