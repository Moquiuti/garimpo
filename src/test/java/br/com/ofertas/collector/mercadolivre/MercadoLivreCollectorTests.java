package br.com.ofertas.collector.mercadolivre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

class MercadoLivreCollectorTests {
	@Test
	void collectsPagesAndNormalizesOptionalFields() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo("https://example.test/sites/MLB/search?sort=sold_quantity_desc&limit=50&offset=0&q=shampoo&category=MLB123"))
				.andExpect(method(HttpMethod.GET))
				.andExpect(header("User-Agent", "garimpo/1.0 (contato do projeto)"))
				.andExpect(header("Accept", "application/json"))
				.andRespond(withSuccess("""
						{"paging":{"total":2},"results":[{"id":"MLB1","title":"Shampoo","price":75.00,
						"original_price":100.00,"category_id":"MLB123","sold_quantity":42,
						"thumbnail":"https://example.test/img","permalink":"https://example.test/item",
						"attributes":[{"id":"RATING","value_name":"4.5"}]}]}
						""", MediaType.APPLICATION_JSON));
		server.expect(requestTo("https://example.test/sites/MLB/search?sort=sold_quantity_desc&limit=50&offset=1&q=shampoo&category=MLB123"))
				.andRespond(withSuccess("""
						{"paging":{"total":2},"results":[{"id":"MLB2","title":"Outro",
						"price":12,"original_price":0,"permalink":"https://example.test/other"}]}
						""", MediaType.APPLICATION_JSON));
		var result = new MercadoLivreCollector(builder, "https://example.test").collect("shampoo", "MLB123");
		assertThat(result).hasSize(2);
		assertThat(result.getFirst().discountPct()).isEqualByComparingTo("25.00");
		assertThat(result.getFirst().soldTotal()).isEqualTo(42L);
		assertThat(result.getFirst().rating()).isEqualByComparingTo("4.5");
		assertThat(result.getFirst().category()).isEqualTo("MLB123");
		assertThat(result.get(1).discountPct()).isNull();
		assertThat(result.get(1).soldTotal()).isNull();
		assertThat(result.get(1).rating()).isNull();
		server.verify();
	}

	@Test
	void handlesCategoryOnlyAndReportsHttpErrors() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo("https://example.test/sites/MLB/search?sort=sold_quantity_desc&limit=50&offset=0&category=MLB123"))
				.andRespond(withStatus(HttpStatus.FORBIDDEN));
		var collector = new MercadoLivreCollector(builder, "https://example.test");
		assertThatThrownBy(() -> collector.collect(null, "MLB123"))
				.isInstanceOf(RestClientResponseException.class);
		server.verify();
	}

	@Test
	void rejectsIncompleteData() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo("https://example.test/sites/MLB/search?sort=sold_quantity_desc&limit=50&offset=0&q=x"))
				.andRespond(withSuccess("""
						{"paging":{"total":1},"results":[{"id":"1","price":10}]}
						""", MediaType.APPLICATION_JSON));
		assertThatThrownBy(() -> new MercadoLivreCollector(builder, "https://example.test").collect("x", null))
				.isInstanceOf(IllegalStateException.class);
	}
}
