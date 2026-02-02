package org.example;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;


@SpringBootApplication
public class IzbaApp {
    BCryptPasswordEncoder bc;

    public static void main(String[] args) {
        SpringApplication.run(IzbaApp.class, args);
    }


    @Bean
    public CommandLineRunner initData(BCryptPasswordEncoder bc) {
        return args -> {
            System.out.println("Adres panelu: http://localhost:8081/index.html");

        };
    }
}