package com.example.dam;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Title and description of the Swagger UI page (/swagger-ui.html). */
@Configuration
public class ApiDocsConfig {
    @Bean
    public OpenAPI assetPlatformApi() {
        return new OpenAPI().info(new Info()
                .title("Asset Platform API")
                .version("0.1 (prototype)")
                .description("Asset API of the Integration Layer. Uploads use direct binary upload: start an upload to get a signed URL, "
                        + "PUT the file straight to storage, then complete. Every change publishes AssetCreated, AssetUpdated or AssetDeleted to Kafka."));
    }
}
