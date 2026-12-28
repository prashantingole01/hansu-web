package com.hansucontrols.service.account;

import com.hansucontrols.service.account.AccountDtos.Account;
import com.hansucontrols.service.account.AccountDtos.PasswordChange;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/** The signed-in admin's own account (ROLE_ADMIN, see SecurityConfig). */
@RestController
@RequestMapping("/api/admin/account")
public class AdminAccountController {

	private final AdminAccountService service;

	public AdminAccountController(AdminAccountService service) {
		this.service = service;
	}

	@GetMapping
	public Account get(@AuthenticationPrincipal UserDetails user) {
		return service.get(user.getUsername());
	}

	/**
	 * Changes the signed-in admin's password. Every later request must use the new password, so the admin panel
	 * updates its saved sign-in right after this succeeds.
	 */
	@PutMapping(path = "/password", consumes = MediaType.APPLICATION_JSON_VALUE)
	public Account changePassword(@AuthenticationPrincipal UserDetails user, @Valid @RequestBody PasswordChange req) {
		return service.changePassword(user.getUsername(), req.currentPassword(), req.newPassword());
	}
}
