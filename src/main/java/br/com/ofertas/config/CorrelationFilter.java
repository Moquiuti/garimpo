package br.com.ofertas.config;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationFilter extends OncePerRequestFilter {
	private static final Logger log = LoggerFactory.getLogger(CorrelationFilter.class);

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String id = UUID.randomUUID().toString();
		long start = System.nanoTime();
		MDC.put("correlation_id", id);
		response.setHeader("X-Correlation-Id", id);
		try {
			chain.doFilter(request, response);
		}
		finally {
			log.atInfo().addKeyValue("event", "http_request")
					.addKeyValue("method", request.getMethod())
					.addKeyValue("status", response.getStatus())
					.addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000)
					.log("Requisicao concluida");
			MDC.remove("correlation_id");
		}
	}
}
