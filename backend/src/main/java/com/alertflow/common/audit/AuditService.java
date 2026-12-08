package com.alertflow.common.audit;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Denetim izi yazar (SEC-9). Kayıt ayrı transaction'da yazılır; çağıran işlem geri alınsa da iz kalır.
 */
@Service
public class AuditService {

	private final AuditLogRepository repository;

	private final Clock clock;

	private final JsonMapper jsonMapper;

	private final CurrentUserIdProvider currentUser;

	public AuditService(AuditLogRepository repository, Clock clock, JsonMapper jsonMapper,
			CurrentUserIdProvider currentUser) {
		this.repository = repository;
		this.clock = clock;
		this.jsonMapper = jsonMapper;
		this.currentUser = currentUser;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(AuditAction action, Long userId, String ip, String targetType, String targetId,
			Map<String, ?> details) {
		String json = (details == null || details.isEmpty()) ? null : this.jsonMapper.writeValueAsString(details);
		this.repository.save(new AuditLog(this.clock.instant(), userId, ip, action, targetType, targetId, json));
	}

	/** Oturumdaki kullanıcı ve isteğin IP adresiyle kaydeder. */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void recordCurrent(AuditAction action, HttpServletRequest request, String targetType, String targetId) {
		record(action, this.currentUser.currentUserId().orElse(null), ClientIp.of(request), targetType, targetId,
				null);
	}

	@Transactional(readOnly = true)
	public List<AuditLog> findByAction(AuditAction action) {
		return this.repository.findByActionOrderByIdAsc(action);
	}

}
