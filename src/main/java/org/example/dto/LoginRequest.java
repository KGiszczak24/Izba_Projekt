package org.example.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class LoginRequest {
    @JsonProperty("pesel")
    private String pesel;

    @JsonProperty("haslo")
    private String haslo;

    public LoginRequest() {}

    public String getPESEL() { return pesel; }
    public void setPESEL(String PESEL) {
        this.pesel = PESEL;
    }

    public String getHaslo() { return haslo; }
    public void setHaslo(String haslo) { this.haslo = haslo; }
}