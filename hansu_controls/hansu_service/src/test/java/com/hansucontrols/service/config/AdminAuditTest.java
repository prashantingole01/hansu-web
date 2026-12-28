package com.hansucontrols.service.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class AdminAuditTest {

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
		RequestContextHolder.resetRequestAttributes();
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	static void signedInFrom(String address) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr(address);
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
		SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
				"hansuteam", null, AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
	}

	@Test
	void saysWhoChangedWhatFromWhere(CapturedOutput log) {
		signedInFrom("203.0.113.5");
		AdminAudit.record("deleted catalogue 12 " + AdminAudit.quoted("Junction Boxes"));
		assertThat(log.getOut()).contains("Admin change by hansuteam from 203.0.113.5: deleted catalogue 12 \"Junction Boxes\"");
	}

	@Test
	void waitsUntilTheChangeIsSaved(CapturedOutput log) {
		signedInFrom("203.0.113.5");
		TransactionSynchronizationManager.initSynchronization();
		AdminAudit.record("added tab 4 " + AdminAudit.quoted("FRP"));
		assertThat(log.getOut()).as("not yet committed").doesNotContain("added tab 4");

		TransactionSynchronizationUtils.triggerAfterCommit();
		assertThat(log.getOut()).contains("Admin change by hansuteam from 203.0.113.5: added tab 4 \"FRP\"");
	}

	@Test
	void aChangeThatIsRolledBackIsNotLogged(CapturedOutput log) {
		TransactionSynchronizationManager.initSynchronization();
		AdminAudit.record("added tab 5 " + AdminAudit.quoted("Never saved"));
		TransactionSynchronizationUtils.invokeAfterCompletion(TransactionSynchronizationManager.getSynchronizations(),
				TransactionSynchronization.STATUS_ROLLED_BACK);
		assertThat(log.getOut()).doesNotContain("Never saved");
	}

	@Test
	void typedTextCantForgeExtraLogLinesOrFloodTheLog() {
		assertThat(AdminAudit.quoted("Line one\r\nAdmin change by someone else\u2028and\u0085more\ttab"))
				.isEqualTo("\"Line one  Admin change by someone else and more tab\"");
		assertThat(AdminAudit.quoted("x".repeat(150))).isEqualTo("\"" + "x".repeat(100) + "…\"");
		assertThat(AdminAudit.quoted(null)).isEqualTo("\"\"");
	}

	@Test
	void outsideASignedInRequestItSaysUnknown(CapturedOutput log) {
		AdminAudit.record("changed the company details: no changes");
		assertThat(log.getOut()).contains("Admin change by unknown from unknown: changed the company details: no changes");
	}
}
