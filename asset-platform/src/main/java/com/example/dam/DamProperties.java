package com.example.dam;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "dam")
public record DamProperties(Topics topics, Storage storage, Rules rules, Producer producer) {
    public record Topics(String raw, String business, String deadLetter) {}
    public record Storage(String endpoint, String bucket, String region, int uploadUrlMinutes) {}
    public record Rules(List<String> allowedTypes, long maxBytes, List<String> requiredMetadata) {}
    public record Producer(long pollMs) {}
}
