package com.personalsite.blog.auth.security;

import com.personalsite.blog.auth.domain.AdminPrincipal;
import com.personalsite.blog.auth.domain.AdminUser;
import com.personalsite.blog.auth.mapper.AdminUserMapper;
import com.personalsite.blog.auth.service.InvalidTokenException;
import com.personalsite.blog.auth.service.JwtService;
import com.personalsite.blog.common.web.RequestIdFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Authenticates requests carrying an Authorization: Bearer token. Missing, malformed, expired,
 * wrongly signed or revoked tokens leave the request unauthenticated; protected endpoints then
 * answer 401 UNAUTHORIZED through the security entry point.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final AdminUserMapper adminUserMapper;

    public JwtAuthenticationFilter(JwtService jwtService, AdminUserMapper adminUserMapper) {
        this.jwtService = jwtService;
        this.adminUserMapper = adminUserMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            if (!token.isEmpty()) {
                authenticate(request, token);
            }
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, String token) {
        JwtService.ParsedToken parsed;
        try {
            parsed = jwtService.parse(token);
        } catch (InvalidTokenException ex) {
            SecurityContextHolder.clearContext();
            return;
        }
        AdminUser user = adminUserMapper.findByUsername(parsed.username());
        if (user == null || user.getId() == null || !Boolean.TRUE.equals(user.getEnabled())
                || user.getTokenVersion() == null || user.getTokenVersion() != parsed.tokenVersion()
                || !JwtService.isKnownRole(parsed.role())) {
            SecurityContextHolder.clearContext();
            return;
        }
        AdminPrincipal principal = new AdminPrincipal(user.getId(), user.getUsername(), parsed.role(), parsed.tokenVersion());
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + parsed.role())));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        if (JwtService.ROLE_ADMIN.equals(parsed.role())) {
            request.setAttribute(RequestIdFilter.ADMIN_ID_ATTRIBUTE, user.getId());
        }
    }
}
