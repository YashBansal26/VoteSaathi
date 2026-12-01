package com.votesaathi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class VoteSaathiApplication {
    public static void main(String[] args) {
        SpringApplication.run(VoteSaathiApplication.class, args);
    }
}
