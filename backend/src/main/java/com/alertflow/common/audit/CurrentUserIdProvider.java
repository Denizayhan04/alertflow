package com.alertflow.common.audit;

import java.util.Optional;

/**
 * Oturumdaki kullanıcının kimliğini verir. {@code auth} paketi uygular; {@code common} auth'a bağımlı olmaz.
 */
public interface CurrentUserIdProvider {

	Optional<Long> currentUserId();

}
