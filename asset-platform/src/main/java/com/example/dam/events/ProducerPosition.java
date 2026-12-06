package com.example.dam.events;

import jakarta.persistence.*;
import java.time.Instant;

/** The producer's bookmark in the journal. Moved only after Kafka confirms the write. */
@Entity
@Table(name = "producer_position")
public class ProducerPosition {
    @Id private String name;
    private long position;
    private Instant updatedAt;

    protected ProducerPosition() {}
    public ProducerPosition(String name) { this.name = name; this.updatedAt = Instant.now(); }

    public String getName() { return name; }
    public long getPosition() { return position; }
    public void moveTo(long position) { this.position = position; this.updatedAt = Instant.now(); }
}
