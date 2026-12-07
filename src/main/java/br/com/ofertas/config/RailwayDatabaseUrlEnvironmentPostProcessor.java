package br.com.ofertas.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

public class RailwayDatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {
	@Override
	public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
		String url = environment.getProperty("DATABASE_URL");
		if (url == null || (!url.startsWith("postgres://") && !url.startsWith("postgresql://"))) {
			return;
		}
		try {
			URI uri = new URI(url);
			if (uri.getHost() == null || uri.getRawUserInfo() == null || uri.getPath() == null
					|| uri.getPath().length() < 2 || uri.getRawFragment() != null) {
				throw new IllegalArgumentException("DATABASE_URL do PostgreSQL invalida");
			}
			String[] credentials = uri.getRawUserInfo().split(":", 2);
			if (credentials.length != 2 || credentials[0].isEmpty() || credentials[1].isEmpty()) {
				throw new IllegalArgumentException("DATABASE_URL deve incluir usuario e senha");
			}
			if (uri.getRawQuery() != null
					&& !uri.getRawQuery().matches("sslmode=(disable|allow|prefer|require|verify-ca|verify-full)")) {
				throw new IllegalArgumentException("Parametros de DATABASE_URL nao suportados");
			}
			String host = uri.getHost();
			if (host.contains(":") && !host.startsWith("[")) {
				host = "[" + host + "]";
			}
			String jdbc = "jdbc:postgresql://" + host
					+ (uri.getPort() < 0 ? "" : ":" + uri.getPort()) + uri.getRawPath()
					+ (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
			Map<String, Object> values = new HashMap<>();
			values.put("spring.datasource.url", jdbc);
			values.put("spring.datasource.username", decode(credentials[0]));
			values.put("spring.datasource.password", decode(credentials[1]));
			environment.getPropertySources().addFirst(new MapPropertySource("railwayDatabaseUrl", values));
		}
		catch (URISyntaxException | IllegalArgumentException ex) {
			throw new IllegalArgumentException("DATABASE_URL do PostgreSQL invalida");
		}
	}

	private String decode(String value) {
		return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
	}
}
