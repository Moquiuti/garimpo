package br.com.ofertas.admin;

import java.util.Map;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiExceptionHandler {
	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(ResponseStatusException.class)
	ResponseEntity<Map<String, String>> status(ResponseStatusException ex) {
		return ResponseEntity.status(ex.getStatusCode()).body(body(ex.getReason()));
	}

	@ExceptionHandler({ConstraintViolationException.class, MethodArgumentNotValidException.class,
			MethodArgumentTypeMismatchException.class})
	ResponseEntity<Map<String, String>> invalid(Exception ex) {
		return ResponseEntity.badRequest().body(body("Entrada invalida; verifique os campos informados"));
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<Map<String, String>> unexpected(Exception ex) {
		StackTraceElement frame = java.util.Arrays.stream(ex.getStackTrace())
				.filter(element -> element.getClassName().startsWith("br.com.ofertas."))
				.findFirst().orElse(null);
		String correlationId = correlationId();
		log.atError().addKeyValue("event", "unexpected_error")
				.addKeyValue("correlation_id", correlationId)
				.addKeyValue("exception_type", ex.getClass().getName())
				.addKeyValue("location", frame == null ? "indisponivel" : frame.toString())
				.setCause(ex)
				.log("Falha interna");
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body("Erro interno"));
	}

	private Map<String, String> body(String message) {
		String id = correlationId();
		return Map.of("message", message == null ? "Erro na requisicao" : message,
				"correlationId", id == null ? "indisponivel" : id);
	}

	private String correlationId() {
		String id = MDC.get("correlation_id");
		return id == null ? "indisponivel" : id;
	}
}
