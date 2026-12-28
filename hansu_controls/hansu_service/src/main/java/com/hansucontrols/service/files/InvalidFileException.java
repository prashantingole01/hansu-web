package com.hansucontrols.service.files;

/** The uploaded file is empty or of a type the target doesn't accept. */
public class InvalidFileException extends RuntimeException {

	public InvalidFileException(String message) {
		super(message);
	}
}
