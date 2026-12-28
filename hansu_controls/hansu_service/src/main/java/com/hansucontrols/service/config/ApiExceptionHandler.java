package com.hansucontrols.service.config;

import com.hansucontrols.service.files.FileTooLargeException;
import com.hansucontrols.service.files.InvalidFileException;
import com.hansucontrols.service.product.DuplicateProductException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Errors as RFC 9457 problem details. Validation failures list each bad field under "errors",
 * e.g. {"errors": {"name": "must not be blank", "drawing.length": "must be greater than 0"}}.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private final DataSize maxFileSize;

	public ApiExceptionHandler(@Value("${spring.servlet.multipart.max-file-size:1MB}") DataSize maxFileSize) {
		this.maxFileSize = maxFileSize;
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(
			MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		Map<String, String> errors = new LinkedHashMap<>();
		for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
			errors.putIfAbsent(fe.getField(), fe.getDefaultMessage());
		}
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Some fields are invalid");
		body.setProperty("errors", errors);
		return ResponseEntity.badRequest().body(body);
	}

	@ExceptionHandler(DuplicateProductException.class)
	ProblemDetail duplicate(DuplicateProductException ex) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
		body.setProperty("errors", Map.of(ex.getField(), ex.getMessage()));
		return body;
	}

	@ExceptionHandler(InvalidFieldException.class)
	ProblemDetail invalidField(InvalidFieldException ex) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
		body.setProperty("errors", Map.of(ex.getField(), ex.getMessage()));
		return body;
	}

	@ExceptionHandler(InvalidFileException.class)
	ProblemDetail invalidFile(InvalidFileException ex) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getMessage());
		body.setProperty("errors", Map.of("file", ex.getMessage()));
		return body;
	}

	@ExceptionHandler(FileTooLargeException.class)
	ResponseEntity<ProblemDetail> fileTooLarge(FileTooLargeException ex) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, ex.getMessage());
		body.setProperty("errors", Map.of("file", ex.getMessage()));
		return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).body(body);
	}

	@Override
	protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
			MaxUploadSizeExceededException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		String limit = maxFileSize.toMegabytes() + " MB";
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, "The file is larger than " + limit);
		body.setProperty("errors", Map.of("file", "The file is larger than " + limit));
		return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).body(body);
	}

	/**
	 * An upload request that can't be read as a file upload (no boundary, cut off, not multipart at all). Spring reads it
	 * before choosing the controller, so without this it would end as a 500. Too large stays a 413, above.
	 */
	@ExceptionHandler(MultipartException.class)
	ProblemDetail brokenUpload(MultipartException ex) {
		String message = "The upload couldn't be read. Choose the file again and upload it.";
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, message);
		body.setProperty("errors", Map.of("file", message));
		return body;
	}

	/** Fallback for a unique key clash that slipped past the service checks (e.g. two saves racing). */
	@ExceptionHandler(DataIntegrityViolationException.class)
	ProblemDetail integrity(DataIntegrityViolationException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The change conflicts with existing data");
	}
}
