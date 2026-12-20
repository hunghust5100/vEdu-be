package com.edu.exam.classroom.repository;

import com.edu.exam.classroom.entity.Classroom;
import com.edu.exam.classroom.entity.ClassroomStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Repository truy vấn lớp học {@link Classroom} theo UUID, {@code numericId}, {@code joinCode} và lọc động.
 */
public interface ClassroomRepository
        extends JpaRepository<Classroom, UUID>, JpaSpecificationExecutor<Classroom> {

    Optional<Classroom> findByIdAndStatusNot(UUID id, ClassroomStatus excludedStatus);

    Optional<Classroom> findByNumericIdAndStatusNot(Long numericId, ClassroomStatus excludedStatus);

    Optional<Classroom> findByJoinCodeIgnoreCaseAndStatusNot(String joinCode, ClassroomStatus excludedStatus);

    boolean existsByJoinCodeIgnoreCaseAndStatusNot(String joinCode, ClassroomStatus excludedStatus);
}
