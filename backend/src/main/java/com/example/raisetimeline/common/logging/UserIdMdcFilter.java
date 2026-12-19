package com.example.raisetimeline.common.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * JWT で認証済みのリクエストなら、ユーザ ID を MDC の userId に入れる（docs/09_logging.md 5章）。
 *
 * <p>Spring Security のフィルタチェーンの中、JWT の検証の後ろに置く（SecurityConfig）。値は RequestLoggingFilter
 * がリクエストの終わりに消すので、アクセスログにも userId が付く。Bean にするとサーブレットのフィルタとしても登録されてしまうので、Bean にはしない。
 */
public class UserIdMdcFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken jwt && jwt.isAuthenticated()) {
      MDC.put(RequestLoggingFilter.MDC_USER_ID, jwt.getToken().getSubject());
    }
    chain.doFilter(request, response);
  }
}
