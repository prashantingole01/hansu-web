package com.hansucontrols.service.files;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

/**
 * Where uploaded files live. Keys look like "catalogues/3f2c…e1.pdf".
 * The local-folder implementation is used in dev; an S3/R2 one can replace it in production.
 */
public interface FileStorage {

	void store(String key, InputStream content) throws IOException;

	Optional<Resource> load(String key);

	void delete(String key) throws IOException;
}
