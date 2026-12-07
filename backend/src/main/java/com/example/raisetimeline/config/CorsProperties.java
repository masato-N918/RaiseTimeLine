package com.example.raisetimeline.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** CORS で許可するオリジン（app.cors.*）。ローカル開発時だけ http://localhost:5173 を許可する。 */
@ConfigurationProperties("app.cors")
public record CorsProperties(List<String> allowedOrigins) {

  public CorsProperties {
    allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
  }
}
