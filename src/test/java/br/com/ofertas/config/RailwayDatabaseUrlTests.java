package br.com.ofertas.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class RailwayDatabaseUrlTests {
	private final RailwayDatabaseUrlEnvironmentPostProcessor processor = new RailwayDatabaseUrlEnvironmentPostProcessor();

	@Test
	void convertsRailwayUrlWithoutExposingCredentialsInJdbcUrl() {
		MockEnvironment environment = new MockEnvironment()
				.withProperty("DATABASE_URL", "postgresql://user%40example:pass%2Bword@localhost:5432/ofertas?sslmode=require");
		processor.postProcessEnvironment(environment, null);
		assertThat(environment.getProperty("spring.datasource.url"))
				.isEqualTo("jdbc:postgresql://localhost:5432/ofertas?sslmode=require");
		assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("user@example");
		assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("pass+word");
	}

	@Test
	void preservesJdbcConfigurationAndRedactsInvalidUrl() {
		MockEnvironment jdbc = new MockEnvironment().withProperty("DATABASE_URL", "jdbc:postgresql://localhost/ofertas");
		processor.postProcessEnvironment(jdbc, null);
		assertThat(jdbc.getProperty("spring.datasource.url")).isNull();
		MockEnvironment invalid = new MockEnvironment().withProperty("DATABASE_URL", "postgres://user:secret@");
		assertThatThrownBy(() -> processor.postProcessEnvironment(invalid, null))
				.isInstanceOf(IllegalArgumentException.class).hasMessageNotContaining("secret");
	}
}
