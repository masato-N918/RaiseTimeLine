package com.example.raisetimeline.common.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * リクエストごとに requestId を決めて MDC とレスポンスヘッダに入れ、処理が終わったらアクセスログを1行出す（docs/09_logging.md 5章・6章）。
 *
 * <p>Spring Security より前に動かし、認証エラー（401）のリクエストにも requestId とアクセスログが付くようにする。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

  public static final String REQUEST_ID_HEADER = "X-Request-Id";
  public static final String MDC_REQUEST_ID = "requestId";
  public static final String MDC_USER_ID = "userId";

  private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

  /** 受け取ってよい requestId の形。改行などを入れてにせのログ行を作られないようにする。 */
  private static final Pattern VALID_REQUEST_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

  private static final String HEALTH_CHECK_PATH = "/actuator/health";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String requestId = resolveRequestId(request.getHeader(REQUEST_ID_HEADER));
    MDC.put(MDC_REQUEST_ID, requestId);
    response.setHeader(REQUEST_ID_HEADER, requestId);
    long start = System.nanoTime();
    boolean failed = true;
    try {
      chain.doFilter(request, response);
      failed = false;
    } finally {
      try {
        if (!isHealthCheck(request)) {
          // 例外がここまで届いたときは、コンテナが 500 を返す
          int status = failed ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
          logAccess(request, status, (System.nanoTime() - start) / 1_000_000);
        }
      } finally {
        // スレッドは使い回されるので、次のリクエストに値が残らないよう必ず消す
        MDC.remove(MDC_REQUEST_ID);
        MDC.remove(MDC_USER_ID);
      }
    }
  }

  static String resolveRequestId(String header) {
    if (header != null && VALID_REQUEST_ID.matcher(header).matches()) {
      return header;
    }
    return UUID.randomUUID().toString();
  }

  private static boolean isHealthCheck(HttpServletRequest request) {
    String path = request.getRequestURI();
    return path.equals(HEALTH_CHECK_PATH) || path.startsWith(HEALTH_CHECK_PATH + "/");
  }

  private static void logAccess(HttpServletRequest request, int status, long durationMs) {
    // パスにクエリ文字列（検索語など）は含めない（docs/09_logging.md 7章）
    String method = request.getMethod();
    String path = request.getRequestURI();
    log.atInfo()
        .addKeyValue("event", "http.access")
        .addKeyValue("method", method)
        .addKeyValue("path", path)
        .addKeyValue("status", status)
        .addKeyValue("durationMs", durationMs)
        .log("{} {} {} {}ms", method, path, status, durationMs);
  }
}
