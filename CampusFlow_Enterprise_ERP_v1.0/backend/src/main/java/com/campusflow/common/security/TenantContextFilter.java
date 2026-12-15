package com.campusflow.common.security;

import com.campusflow.common.tenancy.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Binds the authenticated user's institution to the thread for the duration of the request. */
public class TenantContextFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            Auth.optional().ifPresent(u -> {
                if (u.institutionId() != null) {
                    TenantContext.setTenant(u.institutionId());
                    MDC.put("tenant", u.institutionId().toString());
                } else {
                    TenantContext.setPlatform();
                    MDC.put("tenant", "PLATFORM");
                }
                MDC.put("user", u.userId().toString());
            });
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            MDC.remove("tenant");
            MDC.remove("user");
        }
    }
}
