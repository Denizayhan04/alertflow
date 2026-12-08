package com.alertflow.auth;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.alertflow.admin.Role;
import com.alertflow.admin.User;

/**
 * Oturumda saklanan kullanıcı özeti. Entity saklanmaz; durum ve roller her istekte tazelenir.
 */
public record AuthenticatedUser(long id, String email, String firstName, String lastName, Set<Role> roles)
		implements Serializable {

	@Serial
	private static final long serialVersionUID = 1L;

	static AuthenticatedUser from(User user) {
		return new AuthenticatedUser(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
				user.getRoles());
	}

	Collection<GrantedAuthority> authorities() {
		return List.copyOf(this.roles.stream().map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r.name()))
			.toList());
	}

}
