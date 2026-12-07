package br.com.ofertas.product;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "product")
public class Product {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@Column(name = "created_at", nullable = false)
	private Instant createdAt;
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;
	@Column(nullable = false)
	private String marketplace;
	@Column(name = "external_id", nullable = false)
	private String externalId;
	@Column(nullable = false, columnDefinition = "text")
	private String title;
	@Column(columnDefinition = "text")
	private String category;
	@Column(name = "current_price", nullable = false, precision = 19, scale = 2)
	private BigDecimal currentPrice;
	@Column(name = "previous_price", precision = 19, scale = 2)
	private BigDecimal previousPrice;
	@Column(name = "discount_pct", precision = 5, scale = 2)
	private BigDecimal discountPct;
	@Column(name = "sold_total")
	private Long soldTotal;
	@Column(precision = 3, scale = 2)
	private BigDecimal rating;
	@Column(name = "image_url", columnDefinition = "text")
	private String imageUrl;
	@Column(name = "product_url", nullable = false, columnDefinition = "text")
	private String productUrl;

	protected Product() {
	}

	public Product(ProductData data) {
		this.marketplace = data.marketplace();
		this.externalId = data.externalId();
		this.createdAt = Instant.now();
		update(data);
	}

	public void update(ProductData data) {
		if (!marketplace.equals(data.marketplace()) || !externalId.equals(data.externalId())) {
			throw new IllegalArgumentException("A identidade do produto nao pode ser alterada");
		}
		title = data.title();
		category = data.category();
		currentPrice = data.currentPrice();
		previousPrice = data.previousPrice();
		discountPct = data.discountPct();
		soldTotal = data.soldTotal();
		rating = data.rating();
		imageUrl = data.imageUrl();
		productUrl = data.productUrl();
		updatedAt = Instant.now();
	}

	public Long getId() { return id; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
	public String getMarketplace() { return marketplace; }
	public String getExternalId() { return externalId; }
	public String getTitle() { return title; }
	public String getCategory() { return category; }
	public BigDecimal getCurrentPrice() { return currentPrice; }
	public BigDecimal getPreviousPrice() { return previousPrice; }
	public BigDecimal getDiscountPct() { return discountPct; }
	public Long getSoldTotal() { return soldTotal; }
	public BigDecimal getRating() { return rating; }
	public String getImageUrl() { return imageUrl; }
	public String getProductUrl() { return productUrl; }
}
