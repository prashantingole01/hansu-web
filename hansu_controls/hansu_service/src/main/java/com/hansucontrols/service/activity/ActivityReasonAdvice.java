package com.hansucontrols.service.activity;

import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Notes the reason the admin was given for a refused action (the error answer's detail and field errors), so the
 * action's admin_activity row can say why it failed: "title: must be on one line", "There are already 30 catalogues".
 */
@ControllerAdvice
public class ActivityReasonAdvice implements ResponseBodyAdvice<Object> {

	@Override
	public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
		return true;
	}

	@Override
	public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
			Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request, ServerHttpResponse response) {
		if (body instanceof ProblemDetail problem && request instanceof ServletServerHttpRequest servlet
				&& servlet.getServletRequest().getAttribute(Activity.DRAFT) != null) {
			servlet.getServletRequest().setAttribute(Activity.REASON, reason(problem));
		}
		return body;
	}

	/** The field errors if there are any ("title: must be on one line"), otherwise the detail. */
	static String reason(ProblemDetail problem) {
		if (problem.getProperties() != null && problem.getProperties().get("errors") instanceof Map<?, ?> errors && !errors.isEmpty()) {
			return errors.entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).collect(Collectors.joining("; "));
		}
		return problem.getDetail() != null ? problem.getDetail() : problem.getTitle();
	}
}
