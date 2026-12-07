package br.com.ofertas.collector.mercadolivre;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import br.com.ofertas.collector.Collector;
import br.com.ofertas.product.ProductData;

@Component
public class MercadoLivreCollector implements Collector {
	private static final int PAGE_SIZE = 50;
	private static final Logger log = LoggerFactory.getLogger(MercadoLivreCollector.class);
	private static final String SEARCH_PATH = "/sites/MLB/search";
	private final RestClient client;

	public MercadoLivreCollector(RestClient.Builder builder,
			@Value("${app.mercado-livre.base-url}") String baseUrl) {
		this.client = builder.baseUrl(baseUrl)
				.defaultHeader("User-Agent", "garimpo/1.0 (contato do projeto)")
				.defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE).build();
	}

	@Override
	public String marketplace() {
		return "MERCADO_LIVRE";
	}

	@Override
	public List<ProductData> collect(String searchTerm, String category) {
		if ((searchTerm == null || searchTerm.isBlank()) && (category == null || category.isBlank())) {
			throw new IllegalArgumentException("Informe um termo de busca ou categoria");
		}
		List<ProductData> products = new ArrayList<>();
		int offset = 0;
		while (true) {
			int pageOffset = offset;
			long start = System.nanoTime();
			ResponseEntity<SearchResponse> httpResponse;
			try {
				httpResponse = client.get().uri(uri -> {
				var request = uri.path(SEARCH_PATH)
						.queryParam("sort", "sold_quantity_desc").queryParam("limit", PAGE_SIZE)
						.queryParam("offset", pageOffset);
				if (searchTerm != null && !searchTerm.isBlank()) {
					request.queryParam("q", "{term}");
				}
				if (category != null && !category.isBlank()) {
					request.queryParam("category", "{category}");
				}
				return request.build(Map.of("term", searchTerm == null ? "" : searchTerm,
						"category", category == null ? "" : category));
				}).retrieve().toEntity(SearchResponse.class);
			}
			catch (RestClientResponseException ex) {
				log.atWarn().addKeyValue("event", "collector_http")
						.addKeyValue("marketplace", marketplace()).addKeyValue("url_path", SEARCH_PATH)
						.addKeyValue("offset", pageOffset).addKeyValue("status", ex.getStatusCode().value())
						.addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000)
						.log("Consulta ao marketplace falhou");
				throw ex;
			}
			SearchResponse response = httpResponse.getBody();
			log.atInfo().addKeyValue("event", "collector_http")
					.addKeyValue("marketplace", marketplace()).addKeyValue("url_path", SEARCH_PATH)
					.addKeyValue("offset", pageOffset).addKeyValue("status", httpResponse.getStatusCode().value())
					.addKeyValue("duration_ms", (System.nanoTime() - start) / 1_000_000)
					.addKeyValue("count", response == null || response.results() == null ? 0 : response.results().size())
					.log("Pagina recebida do marketplace");
			if (response == null || response.results() == null || response.paging() == null
					|| response.paging().total() == null) {
				throw new IllegalStateException("Resposta de busca do Mercado Livre incompleta");
			}
			for (SearchItem item : response.results()) {
				products.add(normalize(item));
			}
			if (response.results().isEmpty()) {
				if (offset < response.paging().total()) {
					throw new IllegalStateException("Busca do Mercado Livre terminou antes do total informado");
				}
				break;
			}
			offset = Math.addExact(offset, response.results().size());
			if (offset >= response.paging().total()) {
				break;
			}
		}
		return products;
	}

	private ProductData normalize(SearchItem item) {
		if (item.id() == null || item.id().isBlank() || item.title() == null || item.title().isBlank()
				|| item.price() == null || item.price().signum() < 0
				|| item.permalink() == null || item.permalink().isBlank()) {
			throw new IllegalStateException("Produto do Mercado Livre sem dados obrigatorios");
		}
		BigDecimal discount = null;
		if (item.originalPrice() != null && item.originalPrice().signum() > 0) {
			discount = item.originalPrice().subtract(item.price()).multiply(BigDecimal.valueOf(100))
					.divide(item.originalPrice(), 2, RoundingMode.HALF_UP);
		}
		return new ProductData(marketplace(), item.id(), item.title(), item.categoryId(), item.price(),
				item.originalPrice(), discount, item.soldQuantity(), rating(item.attributes()),
				item.thumbnail(), item.permalink());
	}

	private BigDecimal rating(List<Attribute> attributes) {
		if (attributes == null) {
			return null;
		}
		for (Attribute attribute : attributes) {
			if ("RATING".equals(attribute.id()) && attribute.valueName() != null) {
				try {
					BigDecimal value = new BigDecimal(attribute.valueName());
					if (value.compareTo(BigDecimal.ZERO) >= 0 && value.compareTo(BigDecimal.valueOf(5)) <= 0) {
						return value;
					}
				}
				catch (NumberFormatException ignored) {
					return null;
				}
			}
		}
		return null;
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record SearchResponse(Paging paging, List<SearchItem> results) { }
	@JsonIgnoreProperties(ignoreUnknown = true)
	record Paging(Integer total) { }
	@JsonIgnoreProperties(ignoreUnknown = true)
	record SearchItem(String id, String title, BigDecimal price,
			@JsonProperty("original_price") BigDecimal originalPrice,
			@JsonProperty("category_id") String categoryId,
			@JsonProperty("sold_quantity") Long soldQuantity,
			String thumbnail, String permalink, List<Attribute> attributes) { }
	@JsonIgnoreProperties(ignoreUnknown = true)
	record Attribute(String id, @JsonProperty("value_name") String valueName) { }
}
