package com.thesismate.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.thesismate.model.Meeting;
import com.thesismate.model.MeetingStatus;

public interface MeetingRepository extends JpaRepository<Meeting, Long> {

    boolean existsBySlot_IdAndStatusNot(Long slotId, MeetingStatus status);

    List<Meeting> findByGroup_IdOrderBySlot_StartsAtDescIdDesc(Long groupId);

    List<Meeting> findBySlot_IdInAndStatusNot(Collection<Long> slotIds, MeetingStatus status);

    /** Does the group already have another booked meeting in this time range (for example with its co-supervisor)? */
    @Query("""
            select count(m) > 0 from Meeting m
            where m.group.id = :groupId and m.status = com.thesismate.model.MeetingStatus.BOOKED
              and m.id <> :exceptMeetingId
              and m.slot.startsAt < :endsAt and m.slot.endsAt > :startsAt""")
    boolean overlapsForGroup(@Param("groupId") Long groupId, @Param("startsAt") LocalDateTime startsAt,
                             @Param("endsAt") LocalDateTime endsAt, @Param("exceptMeetingId") Long exceptMeetingId);
}
