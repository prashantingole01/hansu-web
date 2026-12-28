package com.hansucontrols.service.catalogue;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogueDtosTest {

	@Test
	void slugKeepsLettersAndDigits() {
		assertThat(CatalogueDtos.slug("Flameproof Junction Box, 100 mm Dia")).isEqualTo("Flameproof-Junction-Box-100-mm-Dia");
		assertThat(CatalogueDtos.slug("Weatherproof Cast Aluminium (LM-6) Junction Box")).isEqualTo("Weatherproof-Cast-Aluminium-LM-6-Junction-Box");
		assertThat(CatalogueDtos.slug("  Start/Stop  ")).isEqualTo("Start-Stop");
		assertThat(CatalogueDtos.slug("–")).isEqualTo("catalogue");
	}

	@Test
	void fileNameDropsCharactersFilesCannotHave() {
		assertThat(CatalogueDtos.fileName("Flameproof Start/Stop Push Button Station")).isEqualTo("Flameproof Start-Stop Push Button Station.pdf");
		assertThat(CatalogueDtos.fileName("A \"quoted\" name?")).isEqualTo("A -quoted- name-.pdf");
		assertThat(CatalogueDtos.fileName("Junction Box, 100 mm Dia")).isEqualTo("Junction Box, 100 mm Dia.pdf");
		assertThat(CatalogueDtos.fileName("///")).isEqualTo("-.pdf");
	}
}
