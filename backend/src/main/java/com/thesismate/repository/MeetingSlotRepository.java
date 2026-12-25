package com.thesismate.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.MeetingSlot;
import com.thesismate.model.MeetingSlotStatus;

import jakarta.persistence.LockModeType;

public interface MeetingSlotRepository extends JpaRepository<MeetingSlot, Long> {

    /** Locks the slot until the transaction ends, so two groups cannot both book it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from MeetingSlot s where s.id = :id")
    Optional<MeetingSlot> findByIdForUpdate(@Param("id") Long id);

    List<MeetingSlot> findBySupervisor_IdAndStatusOrderByStartsAtAsc(Long supervisorId, MeetingSlotStatus status);

    /** Does the supervisor already have a slot that touches this time range? Back-to-back slots are fine. */
    @Query("""
            select count(s) > 0 from MeetingSlot s
            where s.supervisor.id = :supervisorId and s.status = com.thesismate.model.MeetingSlotStatus.OPEN
              and s.startsAt < :endsAt and s.endsAt > :startsAt""")
    boolean overlapsForSupervisor(@Param("supervisorId") Long supervisorId, @Param("startsAt") LocalDateTime startsAt,
                                  @Param("endsAt") LocalDateTime endsAt);

    /** Future slots of these supervisors that nobody has booked. */
    @Query("""
            select s from MeetingSlot s join fetch s.supervisor
            where s.supervisor.id in :supervisorIds and s.status = com.thesismate.model.MeetingSlotStatus.OPEN
              and s.startsAt > :now
              and not exists (select m.id from Meeting m
                              where m.slot = s and m.status <> com.thesismate.model.MeetingStatus.CANCELLED)
            order by s.startsAt, s.id""")
    List<MeetingSlot> findBookable(@Param("supervisorIds") Collection<Long> supervisorIds,
                                   @Param("now") LocalDateTime now);
}
