package br.com.ofertas.rule;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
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
		log.atInfo().addKeyValue("event", "collection_started").addKeyValue("rule_id", id)
				.log("Coleta iniciada");
		List<SearchRule> rules = jdbc.query(
				"SELECT marketplace, search_term, category FROM filter_rule WHERE id = ?",
				(rs, row) -> new SearchRule(rs.getString("marketplace"), rs.getString("search_term"),
						rs.getString("category")), id);
		if (rules.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Regra nao encontrada");
		}
		SearchRule rule = rules.getFirst();
		Collector collector = collectors.stream().filter(c -> c.marketplace().equals(rule.marketplace()))
				.findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
						"Coletor nao disponivel para o marketplace da regra"));
		if ((rule.term() == null || rule.term().isBlank()) && (rule.category() == null || rule.category().isBlank())) {
			throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Regra sem termo e categoria");
		}
		List<ProductData> collected;
		try {
			collected = collector.collect(rule.term(), rule.category());
		}
		catch (RestClientException | IllegalStateException ex) {
			log.atWarn().addKeyValue("event", "collection_failed").addKeyValue("rule_id", id)
					.addKeyValue("exception_type", ex.getClass().getSimpleName())
					.addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000)
					.log("Falha na coleta do marketplace");
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Falha na consulta ao marketplace");
		}
		List<Product> saved = products.saveAll(collected);
		log.atInfo().addKeyValue("event", "collection_completed").addKeyValue("rule_id", id)
				.addKeyValue("count", saved.size()).addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000)
				.log("Coleta concluida");
		return saved;
	}

	private record SearchRule(String marketplace, String term, String category) { }
}
