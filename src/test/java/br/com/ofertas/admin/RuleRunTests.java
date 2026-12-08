package br.com.ofertas.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.http.HttpStatus;

import br.com.ofertas.collector.mercadolivre.MercadoLivreCollector;
import br.com.ofertas.product.ProductData;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RuleRunTests {
	@Autowired private JdbcTemplate jdbc;
	@Autowired private MockMvc mvc;
	@MockitoBean private MercadoLivreCollector collector;
	private long ruleId;

	@BeforeEach
	void setup() {
		jdbc.update("INSERT INTO destination (name, type, external_ref, daily_cap, quiet_start, quiet_end, active) "
				+ "VALUES ('teste', 'CHANNEL', 'teste', 3, '22:00', '08:00', true)");
		Long destination = jdbc.queryForObject("SELECT MAX(id) FROM destination", Long.class);
		jdbc.update("INSERT INTO filter_rule (name, marketplace, search_term, check_interval_min, destination_id, "
				+ "dedup_window_hours, daily_cap, active) VALUES ('teste', 'MERCADO_LIVRE', 'shampoo', 10, ?, 72, 1, true)",
				destination);
		ruleId = jdbc.queryForObject("SELECT MAX(id) FROM filter_rule", Long.class);
		when(collector.marketplace()).thenReturn("MERCADO_LIVRE");
	}

	@Test
	void savesAndUpdatesWithoutDuplicatesOrDispatches() throws Exception {
		when(collector.collect(eq("shampoo"), any())).thenReturn(List.of(product("100.00")), List.of(product("75.00")));
		mvc.perform(post("/api/rules/{id}/run-now", ruleId).with(user("admin")).with(csrf()))
				.andExpect(status().isOk()).andExpect(header().exists("X-Correlation-Id"))
				.andExpect(jsonPath("$[0].externalId").value("MLB1"));
		mvc.perform(post("/api/rules/{id}/run-now", ruleId).with(user("admin")).with(csrf()))
				.andExpect(status().isOk()).andExpect(jsonPath("$[0].currentPrice").value(75.00));
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product", Integer.class)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dispatch", Integer.class)).isZero();
	}

	@Test
	void requiresAuthenticationAndCsrfAndSurfacesFailure() throws Exception {
		mvc.perform(post("/api/rules/{id}/run-now", ruleId).with(csrf())).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/rules/{id}/run-now", ruleId).with(user("admin"))).andExpect(status().isForbidden());
		when(collector.collect(eq("shampoo"), any())).thenThrow(new HttpClientErrorException(HttpStatus.FORBIDDEN));
		mvc.perform(post("/api/rules/{id}/run-now", ruleId).with(user("admin")).with(csrf()))
				.andExpect(status().isBadGateway());
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product", Integer.class)).isZero();
	}

	@Test
	void rejectsInvalidRuleIdWithoutInternalDetails() throws Exception {
		mvc.perform(post("/api/rules/{id}/run-now", -1).with(user("admin")).with(csrf()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Entrada invalida; verifique os campos informados"))
				.andExpect(jsonPath("$.correlationId").isNotEmpty());
	}

	@Test
	void normalizesMarketplaceBeforeCollectorLookup() throws Exception {
		jdbc.update("UPDATE filter_rule SET marketplace = ' mercado_livre ' WHERE id = ?", ruleId);
		when(collector.collect(eq("shampoo"), any())).thenReturn(List.of(product("100.00")));
		mvc.perform(post("/api/rules/{id}/run-now", ruleId).with(user("admin")).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].externalId").value("MLB1"));
	}

	@Test
	void listsAvailableMarketplacesWhenCollectorIsUnavailable() throws Exception {
		jdbc.update("UPDATE filter_rule SET marketplace = 'SHOPEE' WHERE id = ?", ruleId);
		mvc.perform(post("/api/rules/{id}/run-now", ruleId).with(user("admin")).with(csrf()))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.message")
						.value("Coletor nao disponivel para o marketplace da regra. Disponiveis: MERCADO_LIVRE"));
	}

	private ProductData product(String price) {
		return new ProductData("MERCADO_LIVRE", "MLB1", "Shampoo", null, new BigDecimal(price),
				null, null, null, null, null, "https://example.test/item");
	}
}
