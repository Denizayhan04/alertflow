package com.alertflow.admin;

import java.util.List;

/**
 * Kullanıcı kapatılınca veya rolü kaldırılınca diğer paketlerin yapacağı temizlik (FR-4.14.5, 4.14-A3).
 * {@code oncall} ve {@code escalation} uygular; böylece {@code admin} onlara bağımlı olmaz (PRD 4.1).
 */
public interface UserCleanup {

	enum Reason {
		DEACTIVATED, ON_CALL_ROLE_REMOVED, SUPERVISOR_ROLE_REMOVED
	}

	/** Kapatmadan önce gösterilecek etki satırları. */
	List<String> describeImpact(User user);

	/** Aynı transaction içinde çağrılır. */
	void removeUser(long userId, Reason reason);

}
