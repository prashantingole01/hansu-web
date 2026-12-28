package com.hansucontrols.service.product;

/** A product code or drawing number that must be unique is already used by another product. */
public class DuplicateProductException extends RuntimeException {

	private final String field;

	public DuplicateProductException(String field, String message) {
		super(message);
		this.field = field;
	}

	/** The request field that clashed, e.g. "code" or "drawing.number". */
	public String getField() {
		return field;
	}
}
