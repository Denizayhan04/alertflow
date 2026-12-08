package com.alertflow.common.audit;

import java.util.List;

import org.springframework.data.repository.Repository;

/**
 * Yalnızca ekleme ve okuma; güncelleme ve silme yöntemleri bilinçli olarak yok (SEC-9).
 * Saklama süresi dolan kayıtların silinmesi Faz 3'teki RetentionJob'un işidir.
 */
interface AuditLogRepository extends Repository<AuditLog, Long> {

	AuditLog save(AuditLog log);

	List<AuditLog> findByActionOrderByIdAsc(AuditAction action);

}
