package com.example.dam.asset;

import com.example.dam.DamProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Business rules every upload must pass before anything reaches the DAM. One place, for every app. */
@Component
public class BusinessRules {
    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9._-]+$");
    private final DamProperties.Rules rules;

    public BusinessRules(DamProperties props) { this.rules = props.rules(); }

    public List<String> check(String fileName, long fileSize, Map<String, String> metadata, boolean newAsset) {
        List<String> errors = new ArrayList<>();
        if (newAsset) {
            for (String field : rules.requiredMetadata()) {
                String v = metadata == null ? null : metadata.get(field);
                if (v == null || v.isBlank()) errors.add("Required metadata missing: " + field);
            }
        }
        String ext = fileName.contains(".") ? fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase() : "";
        if (!rules.allowedTypes().contains(ext)) errors.add("File type ." + ext + " is not allowed");
        if (fileSize <= 0) errors.add("File size must be greater than 0");
        if (fileSize > rules.maxBytes()) errors.add("File is larger than the " + (rules.maxBytes() / (1024 * 1024 * 1024)) + " GB limit");
        if (!NAME.matcher(fileName).matches()) errors.add("File name may contain only letters, numbers, dot, dash and underscore");
        return errors;
    }
}
