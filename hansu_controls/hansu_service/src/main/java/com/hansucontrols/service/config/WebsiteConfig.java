package com.hansucontrols.service.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.time.Duration;

/**
 * Serves the built website (hansu_web/dist, packaged into classpath:/static/ by the Maven "website" profile) with
 * clean page addresses: any GET that isn't an API call or a file gets index.html, and the website's router shows
 * the page for that address (or its "Page not found" page). In dev the Vite server does this instead.
 */
@Configuration
public class WebsiteConfig implements WebMvcConfigurer {

	private static final String LOCATION = "classpath:/static/";

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		// Vite puts a content hash in these file names, so a new build never reuses a name: cache for a year.
		registry.addResourceHandler("/assets/**")
				.addResourceLocations(LOCATION + "assets/")
				.setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());

		// Everything else (index.html, logo, seeded photos, badges): browsers check back, so a new build shows at once.
		registry.addResourceHandler("/**")
				.addResourceLocations(LOCATION)
				.setCacheControl(CacheControl.noCache())
				.resourceChain(true)
				.addResolver(new PageAddressResolver());
	}

	/** Finds the file for a path, or index.html for a page address such as "catalogues" or "admin/photos/3". */
	static class PageAddressResolver extends PathResourceResolver {

		@Override
		protected Resource getResource(String path, Resource location) throws IOException {
			if (!path.isEmpty()) {
				Resource file = location.createRelative(path);
				if (file.isReadable()) {
					return file;
				}
			}
			if (!isPageAddress(path)) {
				return null; // 404: an unknown API call, or a missing file
			}
			Resource index = location.createRelative("index.html");
			return index.isReadable() ? index : null;
		}

		/** A page of the website rather than an API call or a file (files have an extension in their last part). */
		static boolean isPageAddress(String path) {
			if (path.equals("api") || path.startsWith("api/") || path.equals("actuator") || path.startsWith("actuator/")) {
				return false;
			}
			return !path.substring(path.lastIndexOf('/') + 1).contains(".");
		}
	}
}
