package com.example.raisetimeline.config;

import com.example.raisetimeline.common.ErrorCode;
import com.example.raisetimeline.common.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Spring Security のフィルタ内で発生したエラーを、共通のエラーレスポンスとして書き出す。 */
@Component
public class JsonErrorWriter {

  private final JsonMapper jsonMapper;

  public JsonErrorWriter(JsonMapper jsonMapper) {
    this.jsonMapper = jsonMapper;
  }

  public void write(HttpServletResponse response, ErrorCode code) throws IOException {
    response.setStatus(code.status().value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    jsonMapper.writeValue(response.getOutputStream(), ErrorResponse.of(code));
  }
}
