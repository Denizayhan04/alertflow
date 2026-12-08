package com.alertflow.admin;

import java.util.List;
import java.util.Set;

import com.alertflow.common.time.TimeRange;

/**
 * Ekipten üye çıkarılınca rotasyon ve takas temizliği (FR-4.15.3, 4.15-A1). {@code oncall} uygular.
 */
public interface TeamMembershipCleanup {

	/** Çıkarma uygulanırsa önümüzdeki 4 haftada oluşacak nöbetçisiz aralıklar. */
	List<TimeRange> gapsIfRemoved(long teamId, Set<Long> userIds);

	void removeMembers(long teamId, Set<Long> userIds);

	/** Ekip silinmeden önce rotasyon sürümleri ve takasları silinir. */
	void teamDeleting(long teamId);

}
