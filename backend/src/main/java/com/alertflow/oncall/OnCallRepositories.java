package com.alertflow.oncall;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface RotationVersionRepository extends JpaRepository<RotationVersion, Long> {

	List<RotationVersion> findByTeamIdOrderByEffectiveFromAsc(long teamId);

	Optional<RotationVersion> findByTeamIdAndEffectiveToIsNull(long teamId);

	List<RotationVersion> findByEffectiveToIsNull();

}

interface ShiftSwapRepository extends JpaRepository<ShiftSwap, Long> {

	List<ShiftSwap> findByTeamIdOrderByStartsAtAsc(long teamId);

	List<ShiftSwap> findByReplacementUserId(long userId);

}
