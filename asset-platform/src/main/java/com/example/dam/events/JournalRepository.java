package com.example.dam.events;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface JournalRepository extends JpaRepository<JournalEvent, Long> {
    List<JournalEvent> findTop100ByIdGreaterThanOrderByIdAsc(long position);

    @Query("select coalesce(max(e.id), 0) from JournalEvent e")
    long latestPosition();
}
