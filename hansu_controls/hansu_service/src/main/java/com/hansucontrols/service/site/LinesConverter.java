package com.hansucontrols.service.site;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Arrays;
import java.util.List;

/** Stores a short list of one-line values (address lines, phone numbers, emails) in one column, one per line. */
@Converter
class LinesConverter implements AttributeConverter<List<String>, String> {

	@Override
	public String convertToDatabaseColumn(List<String> lines) {
		return lines == null ? null : String.join("\n", lines);
	}

	@Override
	public List<String> convertToEntityAttribute(String column) {
		if (column == null || column.isBlank()) {
			return List.of();
		}
		return Arrays.stream(column.split("\\R")).filter(line -> !line.isBlank()).toList();
	}
}
