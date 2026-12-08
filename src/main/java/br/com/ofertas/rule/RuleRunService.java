package br.com.ofertas.rule;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import br.com.ofertas.collector.Collector;
import br.com.ofertas.product.Product;
import br.com.ofertas.product.ProductData;
import br.com.ofertas.product.ProductService;

@Service
public class RuleRunService {
	private static final Logger log = LoggerFactory.getLogger(RuleRunService.class);
	private final JdbcTemplate jdbc;
	private final List<Collector> collectors;
	private final ProductService products;

	public RuleRunService(JdbcTemplate jdbc, List<Collector> collectors, ProductService products) {
		this.jdbc = jdbc;
		this.collectors = collectors;
		this.products = products;
	}

	public List<Product> runNow(long id) {
		long start = System.nanoTime();
		List<SearchRule> rules = jdbc.query(
				"SELECT marketplace, search_term, category FROM filter_rule WHERE id = ?",
				(rs, row) -> new SearchRule(rs.getString("marketplace"), rs.getString("search_term"),
						rs.getString("category")), id);
		if (rules.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Regra nao encontrada");
		}
		SearchRule rule = rules.getFirst();
		Map<String, Collector> collectorsByMarketplace = collectors.stream()
				.collect(Collectors.toMap(collector -> normalizeMarketplace(collector.marketplace()),
						collector -> collector, (first, ignored) -> first, LinkedHashMap::new));
		String availableMarketplaces = collectorsByMarketplace.keySet().stream().sorted()
				.collect(Collectors.joining(", "));
		String normalizedMarketplace = normalizeMarketplace(rule.marketplace());
		Collector collector = collectorsByMarketplace.get(normalizedMarketplace);
		if (collector == null) {
			log.atWarn().addKeyValue("event", "collection_failed").addKeyValue("rule_id", id)
					.addKeyValue("correlation_id", correlationId())
					.addKeyValue("rule_marketplace_raw", rule.marketplace())
					.addKeyValue("rule_marketplace_normalized", normalizedMarketplace)
					.addKeyValue("available_marketplaces", availableMarketplaces)
					.addKeyValue("reason", "collector_unavailable")
					.addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000)
					.log("Coletor indisponivel para o marketplace da regra");
			throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
					"Coletor nao disponivel para o marketplace da regra. Disponiveis: " + availableMarketplaces);
		}
		log.atInfo().addKeyValue("event", "collection_started").addKeyValue("rule_id", id)
				.addKeyValue("correlation_id", correlationId())
				.addKeyValue("rule_marketplace_raw", rule.marketplace())
				.addKeyValue("rule_marketplace_normalized", normalizedMarketplace)
				.addKeyValue("collector_marketplace", collector.marketplace()).log("Coleta iniciada");
		if ((rule.term() == null || rule.term().isBlank()) && (rule.category() == null || rule.category().isBlank())) {
			throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Regra sem termo e categoria");
		}
		List<ProductData> collected;
		try {
			collected = collector.collect(rule.term(), rule.category());
		}
		catch (RestClientResponseException ex) {
			log.atWarn().addKeyValue("event", "collection_failed").addKeyValue("rule_id", id)
					.addKeyValue("correlation_id", correlationId())
					.addKeyValue("rule_marketplace_normalized", normalizedMarketplace)
					.addKeyValue("status", ex.getStatusCode().value())
					.addKeyValue("reason", ex.getClass().getSimpleName())
					.addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000)
					.log("Falha na coleta do marketplace");
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Falha na consulta ao marketplace");
		}
		catch (RestClientException | IllegalStateException ex) {
			log.atWarn().addKeyValue("event", "collection_failed").addKeyValue("rule_id", id)
					.addKeyValue("correlation_id", correlationId())
					.addKeyValue("rule_marketplace_normalized", normalizedMarketplace)
					.addKeyValue("status", "indisponivel").addKeyValue("reason", ex.getClass().getSimpleName())
					.addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000)
					.log("Falha na coleta do marketplace");
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Falha na consulta ao marketplace");
		}
		List<Product> saved = products.saveAll(collected);
		log.atInfo().addKeyValue("event", "collection_completed").addKeyValue("rule_id", id)
				.addKeyValue("correlation_id", correlationId())
				.addKeyValue("rule_marketplace_normalized", normalizedMarketplace)
				.addKeyValue("status", HttpStatus.OK.value())
				.addKeyValue("returned_count", collected.size())
				.addKeyValue("saved_count", saved.size())
				.addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000).log("Coleta concluida");
		return saved;
	}

	private static String normalizeMarketplace(String marketplace) {
		if (marketplace == null) {
			return "";
		}
		return marketplace.trim().toUpperCase(Locale.ROOT);
	}

	private static String correlationId() {
		String id = MDC.get("correlation_id");
		return id == null ? "indisponivel" : id;
	}

	private record SearchRule(String marketplace, String term, String category) { }
}
