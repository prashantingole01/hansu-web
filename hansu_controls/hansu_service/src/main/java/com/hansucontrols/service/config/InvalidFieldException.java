package com.hansucontrols.service.config;

/** A request field passed validation but can't be used, e.g. it points at an upload that no longer exists. Answered with 400. */
public class InvalidFieldException extends RuntimeException {

	private final String field;

	public InvalidFieldException(String field, String message) {
		super(message);
		this.field = field;
	}

	/** The request field at fault, e.g. "fileUrl". */
	public String getField() {
		return field;
	}
}
