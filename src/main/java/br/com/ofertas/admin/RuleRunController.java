package br.com.ofertas.admin;

import java.util.List;

import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.ofertas.product.Product;
import br.com.ofertas.rule.RuleRunService;

@RestController
@Validated
public class RuleRunController {
	private final RuleRunService service;

	public RuleRunController(RuleRunService service) {
		this.service = service;
	}

	@PostMapping("/api/rules/{id}/run-now")
	public List<Product> runNow(@PathVariable @Positive long id) {
		return service.runNow(id);
	}
}
