package com.sslecture.feedback;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FeedbackReadRepository extends JpaRepository<FeedbackRead, FeedbackRead.Key> {

  @Query("select r from FeedbackRead r where r.id.studentId = :studentId")
  List<FeedbackRead> findByStudent(UUID studentId);
}
