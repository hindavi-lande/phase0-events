package com.example.meetings.attendee;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface AttendeeRepository extends JpaRepository<Attendee, UUID> {

    List<Attendee> findAllByMeeting_Id(UUID meetingId);

    @Modifying
    @Transactional
    @Query("delete from Attendee a where a.meeting.id = :meetingId")
    void deleteAllByMeetingId(@Param("meetingId") UUID meetingId);
}
