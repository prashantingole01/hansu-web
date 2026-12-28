package com.hansucontrols.service.files;

/** The upload is within the server's overall limit but over the limit for its kind (e.g. a 6 MB product photo). */
public class FileTooLargeException extends RuntimeException {

	public FileTooLargeException(String message) {
		super(message);
	}
}
