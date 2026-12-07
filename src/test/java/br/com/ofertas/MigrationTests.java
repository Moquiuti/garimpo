package br.com.ofertas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
class MigrationTests {

	@Autowired
	private DataSource dataSource;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private Flyway flyway;

	@Test
	void createsTheMvpTablesAndRequiredIndexes() throws SQLException {
		assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("1");
		try (Connection connection = dataSource.getConnection()) {
			DatabaseMetaData metadata = connection.getMetaData();
			Set<String> tables = Set.of("PRODUCT", "FILTER_RULE", "DESTINATION", "DISPATCH",
					"SUBSCRIBER_CONSENT", "APP_CONFIG");
			for (String table : tables) {
				try (ResultSet columns = metadata.getColumns(null, "PUBLIC", table, null)) {
					List<String> names = new ArrayList<>();
					while (columns.next()) {
						names.add(columns.getString("COLUMN_NAME"));
					}
					assertThat(names).as(table).contains("ID", "CREATED_AT", "UPDATED_AT");
				}
			}
			try (ResultSet snapshot = metadata.getTables(null, "PUBLIC", "PRODUCT_SNAPSHOT", null)) {
				assertThat(snapshot.next()).isFalse();
			}
			assertThat(indexColumns(metadata, "PRODUCT", true))
					.contains(List.of("MARKETPLACE", "EXTERNAL_ID"));
			assertThat(indexColumns(metadata, "DISPATCH", false))
					.contains(List.of("DESTINATION_ID", "STATUS", "CREATED_AT"),
							List.of("PRODUCT_ID", "DESTINATION_ID", "SENT_AT"));
		}
		assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_config", Integer.class)).isZero();
	}

	@Test
	@Transactional
	void enforcesProductUniquenessAndReferences() {
		String insert = "INSERT INTO product (marketplace, external_id, title, current_price, product_url) "
				+ "VALUES (?, ?, ?, ?, ?)";
		jdbcTemplate.update(insert, "MERCADO_LIVRE", "123", "Produto", 10, "https://example.test/123");
		assertThatThrownBy(() -> jdbcTemplate.update(insert, "MERCADO_LIVRE", "123", "Outro", 20,
				"https://example.test/outro")).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update(
				"INSERT INTO subscriber_consent (phone, destination_id, opted_in_at, source) "
						+ "VALUES (?, ?, CURRENT_TIMESTAMP, ?)", "placeholder", -1, "teste"))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	private List<List<String>> indexColumns(DatabaseMetaData metadata, String table, boolean unique)
			throws SQLException {
		Map<String, List<String>> indexes = new LinkedHashMap<>();
		try (ResultSet rows = metadata.getIndexInfo(null, "PUBLIC", table, unique, false)) {
			while (rows.next()) {
				String name = rows.getString("INDEX_NAME");
				String column = rows.getString("COLUMN_NAME");
				if (name != null && column != null) {
					indexes.computeIfAbsent(name, ignored -> new ArrayList<>()).add(column);
				}
			}
		}
		return new ArrayList<>(indexes.values());
	}
}
