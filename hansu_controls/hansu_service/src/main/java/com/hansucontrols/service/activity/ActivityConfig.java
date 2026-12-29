package com.hansucontrols.service.activity;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Runs {@link ActivityRecorder} for the admin API; uploads are left out, since they change nothing until saved. */
@Configuration
public class ActivityConfig implements WebMvcConfigurer {

	private final ActivityRecorder recorder;

	public ActivityConfig(ActivityRecorder recorder) {
		this.recorder = recorder;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(recorder).addPathPatterns("/api/admin/**").excludePathPatterns("/api/admin/files");
	}
}
