package br.com.ofertas.product;

import java.math.BigDecimal;

public record ProductData(
		String marketplace,
		String externalId,
		String title,
		String category,
		BigDecimal currentPrice,
		BigDecimal previousPrice,
		BigDecimal discountPct,
		Long soldTotal,
		BigDecimal rating,
		String imageUrl,
		String productUrl) {
}
