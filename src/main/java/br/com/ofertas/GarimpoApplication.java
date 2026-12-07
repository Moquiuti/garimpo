package br.com.ofertas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.slf4j.MDC;
import java.util.UUID;

@SpringBootApplication
public class GarimpoApplication {

	public static void main(String[] args) {
		MDC.put("correlation_id", UUID.randomUUID().toString());
		try {
			SpringApplication.run(GarimpoApplication.class, args);
		}
		finally {
			MDC.remove("correlation_id");
		}
	}

}
