package com.clothing.erp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "pricing_rules")
public class PricingRule {

	@Id
	private Long id = 1L;

	@Column(nullable = false, precision = 6, scale = 2)
	private BigDecimal wholesaleMarkupPercent = new BigDecimal("50.00");

	@Column(nullable = false, precision = 6, scale = 2)
	private BigDecimal retailMarkupPercent = new BigDecimal("100.00");

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public BigDecimal getWholesaleMarkupPercent() {
		return wholesaleMarkupPercent;
	}

	public void setWholesaleMarkupPercent(BigDecimal wholesaleMarkupPercent) {
		this.wholesaleMarkupPercent = wholesaleMarkupPercent;
	}

	public BigDecimal getRetailMarkupPercent() {
		return retailMarkupPercent;
	}

	public void setRetailMarkupPercent(BigDecimal retailMarkupPercent) {
		this.retailMarkupPercent = retailMarkupPercent;
	}
}
