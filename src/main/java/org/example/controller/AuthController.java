package org.example.controller;

import org.example.dto.LoginRequest;
import org.example.service.PacjentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {

    private final PacjentService pacjentService;

    public AuthController(PacjentService pacjentService) {
        this.pacjentService = pacjentService;
    }

    @PostMapping("/login/pacjent")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {

        return pacjentService.zaloguj(request.getPESEL(), request.getHaslo())
                .map(pacjent -> {
                    System.out.println("SUKCES: Zalogowano " + pacjent.imie());
                    return ResponseEntity.ok(pacjent);
                })
                .orElseGet(() -> {
                    System.out.println("BŁĄD: Niepoprawne dane w bazie");
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
                });
    }
}