package br.com.ofertas.collector;

import java.util.List;

import br.com.ofertas.product.ProductData;

public interface Collector {

	String marketplace();

	List<ProductData> collect(String searchTerm, String category);
}
