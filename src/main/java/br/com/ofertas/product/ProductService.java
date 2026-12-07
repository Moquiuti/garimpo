package br.com.ofertas.product;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {
	private static final Logger log = LoggerFactory.getLogger(ProductService.class);
	private final ProductRepository repository;

	public ProductService(ProductRepository repository) {
		this.repository = repository;
	}

	@Transactional
	public List<Product> saveAll(List<ProductData> products) {
		List<Product> saved = new ArrayList<>();
		int created = 0;
		for (ProductData data : products) {
			var existing = repository.findByMarketplaceAndExternalId(data.marketplace(), data.externalId());
			Product product;
			if (existing.isPresent()) {
				product = existing.get();
				product.update(data);
			}
			else {
				product = new Product(data);
				created++;
			}
			saved.add(repository.save(product));
		}
		repository.flush();
		log.atInfo().addKeyValue("event", "product_persisted").addKeyValue("count", saved.size())
				.addKeyValue("created", created).addKeyValue("updated", saved.size() - created)
				.log("Produtos gravados na transacao");
		return saved;
	}
}
