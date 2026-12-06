package com.example.dam;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Asset platform prototype: the "Integration Layer" in front of the DAM.
 * Asset API (business rules, direct upload, versions, metadata review, search)
 * and event services (journal producer, event processor) publishing to Kafka.
 */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class DamApplication {
    public static void main(String[] args) {
        SpringApplication.run(DamApplication.class, args);
    }
}
